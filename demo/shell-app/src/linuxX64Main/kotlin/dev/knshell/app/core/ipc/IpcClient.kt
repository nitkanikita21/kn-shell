package dev.knshell.app.core.ipc

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean
import platform.posix.close

/** The answer of the shell to a command: [ok] tells success, [text] is the output or the error message. */
data class IpcReply(val ok: Boolean, val text: String)

/** True when a server accepts connections on [path], i.e. a shell is running with that socket. */
fun isServerAlive(path: String): Boolean {
    val fd = connectUnixSocket(path)
    if (fd < 0) return false
    close(fd)
    return true
}

/**
 * Sends [tokens] to the shell listening on [path] and waits for its reply. Blocking; never throws:
 * a missing or broken connection is an [IpcReply] with `ok = false`.
 */
fun send(path: String, tokens: List<String>): IpcReply {
    val fd = connectUnixSocket(path)
    if (fd < 0) return IpcReply(false, "kn-shell is not running (no socket at $path)")
    try {
        if (!writeAll(fd, (encodeRequest(tokens) + "\n").encodeToByteArray())) {
            return IpcReply(false, "Could not send the command to kn-shell")
        }
        val line = readRequestLine(fd, MAX_LINE_BYTES) ?: return IpcReply(false, "The reply from kn-shell is too long")
        return decodeReply(line)
    } catch (e: Exception) {
        return IpcReply(false, "Bad reply from kn-shell: ${e.message}")
    } finally {
        close(fd)
    }
}

/** The shell's reply line as an [IpcReply]. Throws when it is not one of the two reply shapes. */
private fun decodeReply(line: String): IpcReply {
    val obj = Json.parseToJsonElement(line).jsonObject
    return if (obj.getValue("ok").jsonPrimitive.boolean) {
        IpcReply(true, obj.getValue("output").jsonPrimitive.content)
    } else {
        IpcReply(false, obj.getValue("error").jsonPrimitive.content)
    }
}
