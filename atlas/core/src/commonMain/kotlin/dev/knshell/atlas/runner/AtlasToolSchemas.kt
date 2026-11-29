package dev.knshell.atlas.runner

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

// Описи інструментів у формі MCP `tools/list`: name, description, inputSchema (JSON Schema, type object).

// Declared before AtlasTools: top-level properties initialise in textual order.
private val TARGET: JsonObject = buildJsonObject {
    put("type", JsonArray(listOf(JsonPrimitive("integer"), JsonPrimitive("string"))))
    put("description", "Node id (number) or testTag (string) from the tree")
}

/** Every tool of the atlas socket, in the order `tools/list` returns them. */
internal val AtlasTools: JsonArray = JsonArray(
    listOf(
        tool(
            "list_stories",
            "List every story as \"Group/Entry\" with its kind (story or variants) and whether it is selected, " +
                "and every canvas (kind canvas) by its title.",
        ),
        tool(
            "select_story",
            "Select a story by its \"Group/Entry\" name, or open a canvas by its title (case-insensitive). " +
                "The window switches to it.",
            mapOf("story" to field("string", "\"Group/Entry\" name of a story, or the title of a canvas")),
            listOf("story"),
        ),
        tool(
            "get_args",
            "Current values, types, defaults and options or ranges of the args shown in the args panel of the selected story.",
        ),
        tool(
            "set_args",
            "Set several args of the selected story at once. All-or-nothing: if any value is invalid, nothing is set.",
            mapOf("values" to field("object", "Map of arg name to new value: string, boolean, option name, integer or number")),
            listOf("values"),
        ),
        tool(
            "reset_args",
            "Restore every arg of the selected story to its default value.",
        ),
        tool(
            "set_view",
            "Lay the selected matrix out in another view; list_stories tells which views each matrix has.",
            mapOf("view" to field("string", "compose (grouped previews) or table (needs exactly 2 axes)")),
            required = listOf("view"),
        ),
        tool(
            "search_stories",
            "Find stories and canvases by words that occur in their category, group or name, ignoring case.",
            mapOf("query" to field("string", "Words, such as \"button key\"")),
            listOf("query"),
        ),
        tool(
            "check_story",
            "Compare one story or a whole group with its golden pictures and run its play script, on a " +
                "private display. Without arguments, the selected story. Answers when done, or after 45 s " +
                "with running=true: then call check_status.",
            mapOf(
                "story" to field("string", "\"Group/Entry\" name of the story"),
                "group" to field("string", "Group title, to check all its stories"),
            ),
        ),
        tool(
            "check_status",
            "The result of the latest check, waiting up to 45 s while it still runs.",
        ),
        tool(
            "set_width",
            "Hold the preview to a width, to see how a story takes a narrow place.",
            mapOf("width" to field("integer", "320, 640, or 0 for the free width")),
            listOf("width"),
        ),
        tool(
            "set_environment",
            "Put the controls of the surroundings to a named golden set of the catalog, such as its light theme.",
            mapOf("name" to field("string", "Name of the set, as get_controls lists it")),
            listOf("name"),
        ),
        tool(
            "get_controls",
            "The controls of what surrounds every story and canvas (theme, corners and whatever the catalog " +
                "declares): values, types, options or ranges, the named sets and the one in effect.",
        ),
        tool(
            "set_controls",
            "Set several controls of the surroundings at once. All-or-nothing: if any value is invalid, nothing is set.",
            mapOf("values" to field("object", "Map of control name to new value; a colour is \"#RRGGBB\"")),
            listOf("values"),
        ),
        tool(
            "reset_controls",
            "Restore every control of the surroundings to its default value.",
        ),
        tool(
            "focus",
            "Give the keyboard focus to a widget.",
            mapOf("target" to TARGET),
            listOf("target"),
        ),
        tool(
            "press",
            "Press a key (Enter, Space, Escape, Tab, Up, Down, Left, Right, Home, End, PageUp, PageDown, Backspace, Delete, F1-F12) in the hidden atlas.",
            mapOf(
                "key" to field("string", "Key name"),
                "shift" to field("boolean", "Hold Shift"),
                "ctrl" to field("boolean", "Hold Ctrl"),
                "alt" to field("boolean", "Hold Alt"),
                "meta" to field("boolean", "Hold Super"),
            ),
            listOf("key"),
        ),
        tool(
            "type",
            "Type text (letters, digits, spaces and - . , /) into the focused widget of the hidden atlas.",
            mapOf("text" to field("string", "Text to type")),
            listOf("text"),
        ),
        tool(
            "tree",
            "Compact JSON of the widget tree (id, type, testTag, bounds, text, ARIA role, name, states, focus). Optionally only the subtree of a target.",
            mapOf(
                "target" to TARGET,
                "depth" to field("integer", "How many levels of children to include; 0 is the node alone. Default: all"),
            ),
        ),
        tool(
            "screenshot",
            "PNG of the whole composition, or of one node with its background when a target is given.",
            mapOf("target" to TARGET),
        ),
        tool(
            "click",
            "Click a button, or run the click handler of a widget.",
            mapOf("target" to TARGET),
            listOf("target"),
        ),
        tool(
            "set_text",
            "Replace the text of an Entry, as typing would.",
            mapOf("target" to TARGET, "text" to field("string", "New text")),
            listOf("target", "text"),
        ),
        tool(
            "set_checked",
            "Switch a Switch on or off, as a click would.",
            mapOf("target" to TARGET, "checked" to field("boolean", "New state")),
            listOf("target", "checked"),
        ),
        tool(
            "set_value",
            "Move a Slider to a value inside its range.",
            mapOf("target" to TARGET, "value" to field("number", "New slider value")),
            listOf("target", "value"),
        ),
        tool(
            "select",
            "Select an item of a DropDown by its index.",
            mapOf("target" to TARGET, "index" to field("integer", "Zero-based index of the option")),
            listOf("target", "index"),
        ),
        tool(
            "set_state",
            "Force or release a pseudo-state (hover, pressed, focus) on a node.",
            mapOf(
                "target" to TARGET,
                "state" to buildJsonObject {
                    put("type", "string")
                    put("enum", JsonArray(listOf("hover", "pressed", "focus").map { JsonPrimitive(it) }))
                    put("description", "State to force")
                },
                "on" to field("boolean", "true to force the state, false to release it"),
            ),
            listOf("target", "state", "on"),
        ),
    ),
)

private fun field(type: String, description: String): JsonObject = buildJsonObject {
    put("type", type)
    put("description", description)
}

private fun tool(
    name: String,
    description: String,
    properties: Map<String, JsonObject> = emptyMap(),
    required: List<String> = emptyList(),
): JsonObject = buildJsonObject {
    put("name", name)
    put("description", description)
    putJsonObject("inputSchema") {
        put("type", "object")
        put("properties", JsonObject(properties))
        put("required", JsonArray(required.map { JsonPrimitive(it) }))
    }
}
