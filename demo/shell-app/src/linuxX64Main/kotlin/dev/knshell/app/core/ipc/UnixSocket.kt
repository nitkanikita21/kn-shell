@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.knshell.app.core.ipc

import kotlinx.cinterop.*
import platform.posix.*

/** Room for the `sun_path` of a `struct sockaddr_un`: at most 107 characters plus the terminating NUL. */
private const val SUN_PATH_BYTES = 108

/** Size of `struct sockaddr_un` on Linux: `sa_family` (2 bytes), then `sun_path`. */
private const val SOCKADDR_UN_BYTES = 110

/** Longest request or reply line either side accepts. */
internal const val MAX_LINE_BYTES = 64 * 1024

/**
 * Shared by the server and the client. ktor-network does not expose Unix-domain sockets on Kotlin/Native,
 * and `platform.posix` does not bind `struct sockaddr_un` (it lives in <sys/un.h>), so the address is built
 * inline as bytes: sa_family=AF_UNIX at bytes 0-1, the path at offset 2.
 *
 * Runs [block] with the address of [path] and its length; null when the path is too long for `sun_path`.
 */
internal fun <R> withSockaddrUn(path: String, block: (CPointer<sockaddr>, UInt) -> R): R? {
    val pathBytes = path.encodeToByteArray()
    if (pathBytes.size >= SUN_PATH_BYTES) return null
    return memScoped {
        val addr = allocArray<ByteVar>(SOCKADDR_UN_BYTES)
        memset(addr, 0, SOCKADDR_UN_BYTES.toULong())
        addr[0] = AF_UNIX.toByte() // sa_family (little-endian, low byte)
        for (i in pathBytes.indices) {
            addr[2 + i] = pathBytes[i]
        }
        block(addr.reinterpret<sockaddr>(), (2 + pathBytes.size + 1).toUInt())
    }
}

/**
 * Connects to the Unix socket at [path]. Returns the connected descriptor (the caller closes it), or
 * `-errno` when that fails: ENOENT when nothing is there, ECONNREFUSED when no server listens on it.
 */
internal fun connectUnixSocket(path: String): Int {
    val fd = socket(AF_UNIX, SOCK_STREAM, 0)
    if (fd < 0) return -errno
    val connected = withSockaddrUn(path) { addr, len -> connect(fd, addr, len) }
    if (connected == null) {
        close(fd)
        return -EINVAL
    }
    if (connected < 0) {
        val code = errno
        close(fd)
        return -code
    }
    return fd
}

/** Writes all of [bytes] to [fd], looping over partial writes. False when the peer has gone away. */
internal fun writeAll(fd: Int, bytes: ByteArray): Boolean {
    var offset = 0
    while (offset < bytes.size) {
        // MSG_NOSIGNAL: a client that left must not kill the shell with SIGPIPE.
        val written = send(fd, bytes.refTo(offset), (bytes.size - offset).toULong(), MSG_NOSIGNAL)
        if (written < 0) {
            if (errno == EINTR) continue
            return false
        }
        offset += written.toInt()
    }
    return true
}

/**
 * Reads one line from [fd] without its newline: up to the first "\n", or to end of file. Returns null when
 * the line is longer than [max] bytes. A read error ends the line like end of file.
 */
internal fun readRequestLine(fd: Int, max: Int): String? {
    var line = ByteArray(0)
    val chunk = ByteArray(4096)
    while (true) {
        val n = chunk.usePinned { read(fd, it.addressOf(0), chunk.size.toULong()) }.toInt()
        if (n < 0 && errno == EINTR) continue
        if (n <= 0) break
        var end = 0
        while (end < n && chunk[end] != '\n'.code.toByte()) end++
        line += chunk.copyOfRange(0, end)
        if (line.size > max) return null
        if (end < n) break
    }
    return line.decodeToString()
}
