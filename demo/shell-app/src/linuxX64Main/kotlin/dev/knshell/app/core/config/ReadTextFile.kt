package dev.knshell.app.core.config

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.posix.ENOENT
import platform.posix.errno
import platform.posix.ferror
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.strerror

/** The outcome of [readTextFile]: the file's text, its absence, or a reason it could not be read. */
sealed interface FileText {
    data class Text(val text: String) : FileText

    /** The file does not exist. The only case that counts as "use the defaults". */
    data object Missing : FileText

    /** The file exists but cannot be read; [message] reads `<path>: <reason>`. */
    data class Error(val message: String) : FileText
}

/**
 * Reads the whole file at [path] as UTF-8 text. Synchronous, so the first windows see the file's state.
 *
 * Only `ENOENT` from `fopen` means [FileText.Missing]; a file that exists but cannot be opened or read
 * (permissions, a directory, an I/O error) is [FileText.Error], so the caller keeps the last valid config
 * instead of silently falling back to the defaults.
 *
 * The file is read in chunks until end of file rather than sized with `fseek`/`ftell`, which give no
 * usable size for a directory and would hide the read error that a directory produces.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun readTextFile(path: String): FileText {
    val file = fopen(path, "rb") ?: return when (val code = errno) {
        ENOENT -> FileText.Missing
        else -> FileText.Error(describe(path, code))
    }
    try {
        var bytes = ByteArray(CHUNK_SIZE)
        var length = 0
        while (true) {
            if (length == bytes.size) bytes = bytes.copyOf(bytes.size * 2)
            val capacity = bytes.size - length
            val read = bytes.usePinned { pinned ->
                fread(pinned.addressOf(length), 1u, capacity.toULong(), file)
            }.toInt()
            if (read == 0) break
            length += read
        }
        // fread returns 0 both at end of file and on error; only the error flag tells them apart.
        if (ferror(file) != 0) return FileText.Error(describe(path, errno))
        return FileText.Text(bytes.decodeToString(endIndex = length))
    } finally {
        fclose(file)
    }
}

private const val CHUNK_SIZE = 4096

/** `<path>: <strerror text>`; called right after the failing call, while `errno` still holds its code. */
@OptIn(ExperimentalForeignApi::class)
private fun describe(path: String, code: Int): String {
    val reason = strerror(code)?.toKString() ?: "error $code"
    return "$path: $reason"
}
