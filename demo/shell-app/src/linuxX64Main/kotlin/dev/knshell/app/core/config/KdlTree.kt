package dev.knshell.app.core.config

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The KDL document as rust-core hands it over: `ConfigEvent.Loaded.tree`, decoded with `Json { }`. */
@Serializable
data class KdlTree(val file: String, val nodes: List<KdlNode>)

/**
 * One KDL node. [props] is a [JsonObject], which keeps the order the properties were written in.
 * [line] is the 1-based line where the node starts; the decoder puts it into every error message.
 */
@Serializable
data class KdlNode(
    val name: String,
    val line: Int,
    val args: List<JsonPrimitive> = emptyList(),
    val props: JsonObject = JsonObject(emptyMap()),
    val children: List<KdlNode> = emptyList(),
)
