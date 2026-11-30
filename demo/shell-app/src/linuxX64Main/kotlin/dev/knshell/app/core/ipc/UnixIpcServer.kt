@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.knshell.app.core.ipc

import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandResult
import kotlin.concurrent.Volatile
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import platform.posix.*

/**
 * Minimal Unix-domain socket IPC server for Kotlin/Native (linuxX64), routed to the [CommandBus].
 *
 * Each connection carries one request line (see [IpcProtocol]) and gets one reply line, then closes.
 * The accept loop and per-client I/O run on [Dispatchers.IO] (Kotlin/Native worker threads), so blocking
 * [read]/[accept] never freeze the main/UI thread. The accept loop and every client handler are children of
 * [job], so [stop] can wait for the requests in flight and cancel whatever is left.
 */
class UnixIpcServer(
    private val socketPath: String,
    private val scope: CoroutineScope,
    private val bus: CommandBus,
) {
    /** Parent of the accept loop and of every client handler; a child of the scope, so cancelling the scope ends them. */
    private val job: Job = SupervisorJob(scope.coroutineContext[Job])

    /** The listening descriptor, set by [start] before the accept loop launches; -1 when not listening. */
    @Volatile
    private var serverFd: Int = -1

    @Volatile
    private var acceptJob: Job? = null

    /** True once this server has bound [socketPath]; only then does it remove the socket file. */
    @Volatile
    private var owns: Boolean = false

    /**
     * Binds the socket and serves in the background. Binding happens here, on the caller's thread, so the
     * listening descriptor exists by the time [stop] can be called. Does nothing when another shell already
     * owns the path.
     */
    fun start() {
        val fd = bindSocket() ?: return
        serverFd = fd
        println("[ipc] listening on $socketPath")
        acceptJob = scope.launch(job + Dispatchers.IO) {
            acceptLoop(fd)
        }
    }

    /** Binds and listens on [socketPath]. Null, with a message printed, when the path is taken or binding fails. */
    private fun bindSocket(): Int? {
        // A live server owns the path: leave it alone. Only a stale socket file is replaced.
        val probe = connectUnixSocket(socketPath)
        if (probe >= 0) {
            close(probe)
            println("[ipc] another kn-shell owns $socketPath")
            return null
        }
        when (probe) {
            -ECONNREFUSED, -ENOENT -> removeSocketFile(socketPath)
            else -> {
                println("[ipc] cannot use $socketPath: ${strerror(-probe)?.toKString()}")
                return null
            }
        }

        val fd = socket(AF_UNIX, SOCK_STREAM, 0)
        if (fd < 0) {
            perror("[ipc] socket")
            return null
        }
        val bound = withSockaddrUn(socketPath) { addr, len -> bind(fd, addr, len) }
        if (bound == null) {
            println("[ipc] socket path too long: $socketPath")
            close(fd)
            return null
        }
        if (bound < 0) {
            perror("[ipc] bind")
            close(fd)
            return null
        }
        owns = true
        // 0600: only the owner can talk to the shell.
        memScoped { chmod(socketPath.cstr.ptr, 384u) }
        if (listen(fd, 5) < 0) {
            perror("[ipc] listen")
            close(fd)
            removeSocketFile(socketPath)
            owns = false
            return null
        }
        return fd
    }

    private fun acceptLoop(fd: Int) {
        while (job.isActive) {
            val client = accept(fd, null, null)
            if (client < 0) {
                if (errno == EINTR) continue
                // stop() shuts the listening socket down, which makes accept fail: the loop ends here.
                break
            }
            scope.launch(job + Dispatchers.IO) {
                handleClient(client)
            }
        }
    }

    private suspend fun handleClient(clientFd: Int) {
        try {
            val line = readRequestLine(clientFd, MAX_LINE_BYTES)
            val reply = when (line) {
                null -> CommandResult.Error("Bad request: longer than ${MAX_LINE_BYTES / 1024} KiB")
                else -> dispatch(line)
            }
            writeAll(clientFd, (encodeReply(reply) + "\n").encodeToByteArray())
        } finally {
            close(clientFd)
        }
    }

    /** Decodes the request line and runs its command. A malformed request is an error reply, not a crash. */
    private suspend fun dispatch(line: String): CommandResult {
        val tokens = try {
            decodeRequest(line)
        } catch (e: IllegalArgumentException) {
            return CommandResult.Error("Bad request: ${e.message}")
        }
        return bus.dispatch(tokens)
    }

    /**
     * Stops serving: closes the listening socket, waits up to [gracePeriodMs] for the client requests in flight to
     * get their replies, cancels whatever is still running, and removes the socket file if this server bound it.
     * Blocking; safe to call more than once.
     */
    fun stop(gracePeriodMs: Long = 1000) {
        val fd = serverFd
        serverFd = -1
        // shutdown wakes the accept() blocked in the loop; a plain close does not on Linux.
        if (fd >= 0) shutdown(fd, SHUT_RDWR)

        runBlocking {
            withTimeoutOrNull(gracePeriodMs) {
                // The accept loop ends once accept fails; joining it first means no new handler starts
                // after the snapshot below.
                acceptJob?.cancel()
                acceptJob?.join()
                job.children.toList().forEach { it.join() }
            }
        }

        job.cancel()
        if (fd >= 0) close(fd)
        if (owns) {
            owns = false
            removeSocketFile(socketPath)
        }
    }

    private fun removeSocketFile(path: String) {
        memScoped { unlink(path.cstr.ptr) }
    }
}
