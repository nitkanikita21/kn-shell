package dev.knshell.app.core.ipc

import dev.knshell.app.core.commands.CommandResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * The wire format, one line each way:
 *   request: a JSON array of strings, the command's tokens, e.g. ["bar","toggle"]
 *   reply:   {"ok":true,"output":"…"} or {"ok":false,"error":"…"}
 */

/** The request line for [tokens], without the newline. */
internal fun encodeRequest(tokens: List<String>): String = JsonArray(tokens.map { JsonPrimitive(it) }).toString()

/** The tokens of a request line. Throws [IllegalArgumentException] with the reason when it is not a JSON array of strings. */
internal fun decodeRequest(line: String): List<String> {
    val array = Json.parseToJsonElement(line) as? JsonArray
        ?: throw IllegalArgumentException("expected a JSON array of strings")
    return array.map { element ->
        (element as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw IllegalArgumentException("every token must be a string")
    }
}

/** The reply line for [result], without the newline. */
internal fun encodeReply(result: CommandResult): String = when (result) {
    is CommandResult.Ok -> buildJsonObject {
        put("ok", true)
        put("output", result.output)
    }
    is CommandResult.Error -> buildJsonObject {
        put("ok", false)
        put("error", result.message)
    }
}.toString()
