// ---------------------------------------------------------------------------
// AtlasCommands — the request handler of the inspector socket. One JSON request per line, one JSON
// answer per line. `tools/list` and `tools/call` answer in MCP shapes so the daemon can pass them
// through; any other method is a protocol error. The tool schemas live in AtlasToolSchemas.kt.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalEncodingApi::class)

package dev.knshell.atlas.runner

import dev.knshell.compose.Color
import dev.knshell.atlas.core.arg.hexOf
import dev.knshell.atlas.core.arg.colorOf
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.GoldenController
import kotlinx.coroutines.delay
import dev.knshell.inspect.VirtualKeyboard
import dev.knshell.compose.Key
import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.LiveArgs
import dev.knshell.atlas.core.entry.Variants
import dev.knshell.inspect.InspectNode
import dev.knshell.inspect.InteractionState
import dev.knshell.inspect.Inspector
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Answers one protocol request. The [inspector] reads and acts on the window; [idle] waits until the
 * runtime settled, so that the next request sees the UI the previous one produced. Tools that only
 * touch the atlas state (stories, args) never reach the inspector.
 */
class AtlasCommands(
    private val service: AtlasHostService,
    private val inspector: Inspector,
    private val idle: suspend () -> Unit = inspector::awaitIdle,
    /** Present when the atlas runs under headless-compositor, which can press keys. */
    private val keyboard: VirtualKeyboard? = VirtualKeyboard.fromEnvironment(),
    /** The golden check of this atlas; `null` where it cannot run one. */
    private val golden: GoldenController? = null,
) {
    /** One request line in, one answer line out (compact JSON, no raw newline). Never throws except on cancellation. */
    suspend fun handle(line: String): String {
        val response = try {
            dispatch(line)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            errorResponse(JsonNull, "internal error: ${e.message}")
        }
        return Json.encodeToString(JsonElement.serializer(), response)
    }

    private suspend fun dispatch(line: String): JsonObject {
        val parsed = try {
            Json.parseToJsonElement(line)
        } catch (e: Exception) {
            return errorResponse(JsonNull, "malformed JSON: ${e.message}")
        }
        val request = parsed as? JsonObject ?: return errorResponse(JsonNull, "request must be a JSON object")
        val id = request["id"] ?: JsonNull
        val method = request["method"].stringOrNull() ?: return errorResponse(id, "missing method")
        return when (method) {
            "tools/list" -> result(id, buildJsonObject { put("tools", AtlasTools) })
            "tools/call" -> result(id, callTool(request["params"] as? JsonObject ?: JsonObject(emptyMap())))
            else -> errorResponse(id, "unknown method \"$method\"")
        }
    }

    /** Runs one tool; every failure, unknown tools included, becomes an `isError` result. */
    private suspend fun callTool(params: JsonObject): JsonObject {
        val name = params["name"].stringOrNull() ?: return toolResult(listOf(text("missing tool name")), isError = true)
        val arguments = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        return try {
            toolResult(runTool(name, arguments), isError = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            toolResult(listOf(text(e.message ?: "tool \"$name\" failed")), isError = true)
        }
    }

    private suspend fun runTool(name: String, args: JsonObject): List<JsonObject> = when (name) {
        "list_stories" -> listStories()
        "select_story" -> selectStory(args)
        "get_args" -> json(argsReport(requireSelection()))
        "set_args" -> setArgs(args)
        "reset_args" -> resetArgs()
        "set_view" -> setView(args)
        "set_environment" -> setEnvironment(args)
        "get_controls" -> json(controlsReport())
        "set_controls" -> setControls(args)
        "reset_controls" -> resetControls()
        "search_stories" -> searchStories(args)
        "check_story" -> checkStory(args)
        "check_status" -> checkStatus()
        "set_width" -> setWidth(args)
        "focus" -> act(args) { id -> inspector.focus(id) }
        "press" -> press(args)
        "type" -> typeText(args)
        "tree" -> tree(args)
        "screenshot" -> screenshot(args)
        "click" -> act(args) { id -> inspector.click(id) }
        "set_text" -> act(args) { id -> inspector.setText(id, args.str("text")) }
        "set_checked" -> act(args) { id -> inspector.setChecked(id, args.bool("checked")) }
        "set_value" -> act(args) { id -> inspector.setValue(id, args.float("value")) }
        "select" -> act(args) { id -> inspector.select(id, args.int("index")) }
        "set_state" -> act(args) { id -> inspector.setState(id, args.state(), args.bool("on")) }
        else -> throw ToolError("unknown tool \"$name\"")
    }

    // --- atlas state: no inspector calls here -------------------------------------------------

    private fun listStories(): List<JsonObject> {
        val current = service.selection.value
        val stories = service.groups.flatMap { group ->
            group.entries.map { entry ->
                buildJsonObject {
                    put("name", "${group.title}/${entry.name}")
                    put("kind", if (entry is Variants) "variants" else "story")
                    val selected = current != null && current.group === group && current.entry === entry
                    put("selected", selected)
                    if (entry is Variants) {
                        put("view", service.viewOf(entry).name.lowercase())
                        put("views", JsonArray(entry.views.map { JsonPrimitive(it.name.lowercase()) }))
                    }
                }
            }
        }
        val canvases = service.canvases.map { canvas ->
            buildJsonObject {
                put("name", canvas.title)
                put("kind", "canvas")
                put("selected", service.canvas === canvas)
            }
        }
        return json(JsonArray(canvases + stories))
    }

    private suspend fun selectStory(args: JsonObject): List<JsonObject> {
        val spec = args.str("story")
        resolveCanvas(service.canvases, spec)?.let { canvas ->
            service.open(canvas)
            idle()
            return json(
                buildJsonObject {
                    put("selected", canvas.title)
                    put("blocks", JsonArray(canvas.blocks.map { JsonPrimitive(it.title) }))
                },
            )
        }
        val found = resolveStory(service.groups, spec)
            ?: throw ToolError("unknown story \"$spec\"; known stories: ${storyNames()}")
        service.select(found.group, found.entry)
        idle()
        return json(argsReport(found))
    }

    private suspend fun setArgs(args: JsonObject): List<JsonObject> {
        val selection = requireSelection()
        assign(args, panelArgs(selection), service.argsFor(selection), "arg")
        idle()
        return json(argsReport(selection))
    }

    private suspend fun resetArgs(): List<JsonObject> {
        val selection = requireSelection()
        service.argsFor(selection).reset()
        idle()
        return json(argsReport(selection))
    }

    private suspend fun setView(args: JsonObject): List<JsonObject> {
        val selection = requireSelection()
        val matrix = selection.entry as? Variants
            ?: throw ToolError("\"${selection.entry.name}\" is not a matrix: only variants have views")
        val wanted = args.str("view")
        val view = matrix.views.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
            ?: throw ToolError(
                "\"view\" must be one of ${matrix.views.joinToString { it.name.lowercase() }}; got \"$wanted\"",
            )
        service.setView(matrix, view)
        idle()
        return listStories()
    }

    /** Puts the controls to one of the golden sets. */
    private suspend fun setEnvironment(args: JsonObject): List<JsonObject> {
        val wanted = args.str("name")
        val sets = service.controls?.sets.orEmpty()
        val found = sets.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
            ?: throw ToolError("\"name\" must be one of ${sets.joinToString { it.name }.ifEmpty { "(none)" }}")
        service.apply(found)
        idle()
        return json(buildJsonObject { put("environment", found.name) })
    }

    private suspend fun setControls(args: JsonObject): List<JsonObject> {
        assign(args, service.controls?.args.orEmpty(), service.settings, "control")
        idle()
        return json(controlsReport())
    }

    private suspend fun resetControls(): List<JsonObject> {
        service.settings.reset()
        idle()
        return json(controlsReport())
    }

    private fun controlsReport(): JsonObject = buildJsonObject {
        val controls = service.controls
        service.activeSet?.let { put("environment", it.name) }
        put("environments", JsonArray(controls?.sets.orEmpty().map { JsonPrimitive(it.name) }))
        put("controls", JsonArray(controls?.args.orEmpty().map { it.describe(service.settings) }))
    }

    /** Writes the `values` of a call into [live], all of them or, if one is wrong, none. */
    private fun assign(args: JsonObject, known: List<Arg<*>>, live: LiveArgs, kind: String) {
        val values = args["values"] as? JsonObject
            ?: throw ToolError("\"values\" must be an object mapping $kind names to values")
        val problems = mutableListOf<String>()
        val parsed = mutableListOf<Pair<Arg<Any?>, Any?>>()
        for ((name, value) in values) {
            val arg = known.firstOrNull { it.name == name }
            if (arg == null) {
                problems += "unknown $kind \"$name\""
                continue
            }
            try {
                parsed += arg.coerce(value)
            } catch (e: ToolError) {
                problems += e.message.orEmpty()
            }
        }
        // All-or-nothing: nothing is written before every entry checked out.
        if (problems.isNotEmpty()) throw ToolError(problems.joinToString("; "))
        parsed.forEach { (arg, value) -> live.set(arg, value) }
    }

    private fun searchStories(args: JsonObject): List<JsonObject> {
        val found = sidebarSections(service.items, searchWords(args.str("query")))
        return json(
            JsonArray(
                found.flatMap { section ->
                    section.canvases.map { canvas ->
                        buildJsonObject {
                            put("name", canvas.title)
                            put("kind", "canvas")
                            section.category?.let { put("category", it) }
                        }
                    } + section.groups.flatMap { listed ->
                        listed.entries.map { entry ->
                            buildJsonObject {
                                put("name", "${listed.group.title}/${entry.name}")
                                put("kind", if (entry is Variants) "variants" else "story")
                                section.category?.let { put("category", it) }
                            }
                        }
                    }
                },
            ),
        )
    }

    private suspend fun checkStory(args: JsonObject): List<JsonObject> {
        val controller = checker()
        val story = args["story"].stringOrNull()
        val group = args["group"].stringOrNull()
        val filter = when {
            story != null -> resolveStory(service.groups, story)
                ?.let { "${it.group.title}/${it.entry.name}" }
                ?: throw ToolError("unknown story \"$story\"; known stories: ${storyNames()}")
            group != null -> service.groups.firstOrNull { it.title.equals(group, ignoreCase = true) }?.title
                ?: throw ToolError("unknown group \"$group\"")
            else -> requireSelection().let { "${it.group.title}/${it.entry.name}" }
        }
        if (controller.running) throw ToolError("a check is already running; call check_status")
        controller.check(filter)
        return checkStatus()
    }

    /** Waits for a running check, but not so long that the caller gives up on the atlas. */
    private suspend fun checkStatus(): List<JsonObject> {
        val controller = checker()
        var waited = 0L
        while (controller.running && waited < CHECK_WAIT_MS) {
            delay(CHECK_POLL_MS)
            waited += CHECK_POLL_MS
        }
        val filter = controller.lastFilter
        val cases = controller.report?.cases.orEmpty().filter { case ->
            filter == null || case.story == filter || case.story.substringBefore('/') == filter
        }
        return json(
            buildJsonObject {
                put("running", controller.running)
                controller.progress?.let { put("progress", it) }
                filter?.let { put("checked", it) }
                controller.problem?.let { put("problem", it) }
                if (!controller.running) {
                    put("same", cases.count { it.status == CaseStatus.Same })
                    put(
                        "differences",
                        JsonArray(
                            cases.filter { it.status != CaseStatus.Same }.map { case ->
                                buildJsonObject {
                                    put("id", case.id)
                                    put("status", case.status.name)
                                    case.error?.let { put("error", it) }
                                }
                            },
                        ),
                    )
                }
            },
        )
    }

    private fun checker(): GoldenController = golden?.takeIf { it.available }
        ?: throw ToolError("this atlas has no golden configuration: build it through Gradle")

    private suspend fun setWidth(args: JsonObject): List<JsonObject> {
        val width = args.int("width")
        if (width != 0 && width !in PREVIEW_WIDTHS) {
            throw ToolError("\"width\" must be one of ${PREVIEW_WIDTHS.joinToString()} or 0 for free")
        }
        service.view.width = width.takeIf { it != 0 }
        idle()
        return json(buildJsonObject { put("width", width) })
    }

    private suspend fun press(args: JsonObject): List<JsonObject> {
        val name = args.str("key")
        val key = Key.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?.takeUnless { it == Key.Character || it == Key.Unknown }
            ?: throw ToolError("unknown key \"$name\"; use type for printing keys")
        fun held(modifier: String) = args.primitive(modifier)?.booleanOrNull == true
        keys().press(key, held("shift"), held("ctrl"), held("alt"), held("meta"))
        return afterKeys()
    }

    private suspend fun typeText(args: JsonObject): List<JsonObject> {
        keys().type(args.str("text"))
        return afterKeys()
    }

    private fun keys(): VirtualKeyboard = keyboard
        ?: throw ToolError("keys work only in the hidden atlas, which runs under headless-compositor")

    private suspend fun afterKeys(): List<JsonObject> {
        // The events travel through the compositor before the widgets see them.
        delay(KEY_TRAVEL_MS)
        idle()
        return json(buildJsonObject { put("ok", true) })
    }

    private fun requireSelection(): Selection =
        service.selection.value ?: throw ToolError("no story is selected; call select_story first")

    private fun storyNames(): String =
        service.groups.flatMap { group -> group.entries.map { "${group.title}/${it.name}" } }.joinToString()

    /** The args the panel shows for [selection]: axis args of a matrix are set per cell, not here. */
    private fun panelArgs(selection: Selection): List<Arg<*>> = when (val entry = selection.entry) {
        is Variants -> selection.group.args.filterNot { it in entry.axisArgs }
        else -> selection.group.args
    }

    private fun argsReport(selection: Selection): JsonObject {
        val live = service.argsFor(selection)
        return buildJsonObject {
            put("selected", "${selection.group.title}/${selection.entry.name}")
            put("args", JsonArray(panelArgs(selection).map { it.describe(live) }))
        }
    }

    // --- the window: idle before reading or after acting ------------------------------------

    private suspend fun tree(args: JsonObject): List<JsonObject> {
        idle()
        val depth = args.optInt("depth")?.coerceAtLeast(0) ?: Int.MAX_VALUE
        val node = args.targetOrNull()?.let { inspector.find(it) } ?: inspector.tree()
        return json(node.toJson(depth))
    }

    private suspend fun screenshot(args: JsonObject): List<JsonObject> {
        idle()
        val id = args.targetOrNull()?.let { inspector.find(it).id }
        val png = inspector.screenshot(id)
        return listOf(
            buildJsonObject {
                put("type", "image")
                put("data", Base64.Default.encode(png))
                put("mimeType", "image/png")
            },
        )
    }

    /** Runs [perform] on the node named by `target`, then settles and answers with its id. */
    private suspend fun act(args: JsonObject, perform: (Int) -> Unit): List<JsonObject> {
        val id = inspector.find(args.target()).id
        perform(id)
        idle()
        return json(buildJsonObject {
            put("ok", true)
            put("id", id)
        })
    }

    // --- JSON in and out -------------------------------------------------------------------

    private fun InspectNode.toJson(depth: Int): JsonObject = buildJsonObject {
        put("id", id)
        put("type", type)
        testTag?.let { put("testTag", it) }
        putJsonObject("bounds") {
            put("x", bounds.x)
            put("y", bounds.y)
            put("width", bounds.width)
            put("height", bounds.height)
        }
        if (cssClasses.isNotEmpty()) put("cssClasses", JsonArray(cssClasses.map { JsonPrimitive(it) }))
        text?.let { put("text", it) }
        checked?.let { put("checked", it) }
        value?.let { put("value", it) }
        selected?.let { put("selected", it) }
        options?.let { put("options", JsonArray(it.map { option -> JsonPrimitive(option) })) }
        put("visible", visible)
        put("sensitive", sensitive)
        put("role", role)
        this@toJson.name?.let { put("name", it) }
        this@toJson.description?.let { put("description", it) }
        if (states.isNotEmpty()) put("states", JsonObject(states.mapValues { JsonPrimitive(it.value) }))
        if (focused) put("focused", true)
        if (children.isNotEmpty() && depth > 0) {
            put("children", JsonArray(children.map { it.toJson(depth - 1) }))
        }
    }

    private fun Arg<*>.describe(live: LiveArgs): JsonObject = buildJsonObject {
        put("name", name)
        put("type", typeName())
        put("value", jsonOf(valueIn(live)))
        put("default", jsonOf(default))
        if (title != name) put("title", title)
        when (val arg = this@describe) {
            is Arg.Choice<*> -> put("options", JsonArray(arg.options.map { JsonPrimitive(it.toString()) }))
            is Arg.IntNum -> put("range", rangeJson(arg.range.first, arg.range.last))
            is Arg.FloatNum -> put("range", rangeJson(arg.range.start, arg.range.endInclusive))
            is Arg.Paint -> put("swatches", JsonArray(arg.swatches.map { JsonPrimitive(hexOf(it)) }))
            else -> Unit
        }
    }

    private fun Arg<*>.typeName(): String = when (this) {
        is Arg.Text -> "string"
        is Arg.Flag -> "boolean"
        is Arg.Choice<*> -> "enum"
        is Arg.IntNum -> "int"
        is Arg.FloatNum -> "float"
        is Arg.Paint -> "color"
    }

    @Suppress("UNCHECKED_CAST")
    private fun Arg<*>.valueIn(live: LiveArgs): Any? = live[this as Arg<Any?>]

    /** Validates one raw JSON value against this arg; the error names the arg and what it expected. */
    @Suppress("UNCHECKED_CAST")
    private fun Arg<*>.coerce(json: JsonElement): Pair<Arg<Any?>, Any?> = (this as Arg<Any?>) to parseValue(this, json)

    private fun parseValue(arg: Arg<*>, json: JsonElement): Any? {
        fun expected(what: String): Nothing = throw ToolError("arg \"${arg.name}\" expects $what, got $json")
        return when (arg) {
            is Arg.Text -> json.stringOrNull() ?: expected("a string")
            is Arg.Flag -> json.boolOrNull() ?: expected("a boolean")
            is Arg.Choice<*> -> {
                val options = arg.options.joinToString()
                val label = json.stringOrNull() ?: expected("one of $options")
                arg.options.firstOrNull { it.toString().equals(label, ignoreCase = true) }
                    ?: expected("one of $options")
            }
            is Arg.IntNum -> json.numberText()?.toIntOrNull()?.takeIf { it in arg.range }
                ?: expected("an integer in ${arg.range.first}..${arg.range.last}")
            is Arg.FloatNum -> json.numberText()?.toFloatOrNull()?.takeIf { it in arg.range }
                ?: expected("a number in ${arg.range.start}..${arg.range.endInclusive}")
            is Arg.Paint -> json.stringOrNull()?.let(::colorOf) ?: expected("a colour as \"#RRGGBB\"")
        }
    }

    private fun rangeJson(min: Number, max: Number): JsonObject = buildJsonObject {
        put("min", min)
        put("max", max)
    }

    private fun jsonOf(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Color -> JsonPrimitive(hexOf(value))
        else -> JsonPrimitive(value.toString())
    }

    private fun errorResponse(id: JsonElement, message: String): JsonObject = buildJsonObject {
        put("id", id)
        putJsonObject("error") { put("message", message) }
    }

    private fun result(id: JsonElement, result: JsonObject): JsonObject = buildJsonObject {
        put("id", id)
        put("result", result)
    }

    private fun toolResult(content: List<JsonObject>, isError: Boolean): JsonObject = buildJsonObject {
        put("content", JsonArray(content))
        put("isError", isError)
    }

    private fun text(value: String): JsonObject = buildJsonObject {
        put("type", "text")
        put("text", value)
    }

    /** A text item holding [value] as compact JSON. */
    private fun json(value: JsonElement): List<JsonObject> =
        listOf(text(Json.encodeToString(JsonElement.serializer(), value)))
}

/** How long a call waits for a check; well under the daemon's limit for one request. */
private const val CHECK_WAIT_MS = 45_000L
private const val CHECK_POLL_MS = 200L

/** How long a key press needs to reach the widgets. */
private const val KEY_TRAVEL_MS = 40L

/** A request the tool cannot carry out: bad or missing arguments, no selection, unknown names. */
private class ToolError(message: String) : Exception(message)

private fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonElement.boolOrNull(): Boolean? = (this as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

private fun JsonElement.numberText(): String? = (this as? JsonPrimitive)?.takeUnless { it.isString }?.content

private fun JsonObject.primitive(key: String): JsonPrimitive? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }

private fun JsonObject.str(key: String): String =
    primitive(key)?.takeIf { it.isString }?.content ?: throw ToolError("\"$key\" must be a string")

private fun JsonObject.bool(key: String): Boolean =
    primitive(key)?.let { it.takeUnless { p -> p.isString }?.booleanOrNull }
        ?: throw ToolError("\"$key\" must be a boolean")

private fun JsonObject.optInt(key: String): Int? = primitive(key)?.let { p ->
    p.takeUnless { it.isString }?.content?.toIntOrNull() ?: throw ToolError("\"$key\" must be an integer")
}

private fun JsonObject.int(key: String): Int = optInt(key) ?: throw ToolError("\"$key\" is required and must be an integer")

private fun JsonObject.float(key: String): Float =
    primitive(key)?.let { it.takeUnless { p -> p.isString }?.content?.toFloatOrNull() }
        ?: throw ToolError("\"$key\" is required and must be a number")

private fun JsonObject.targetOrNull(): String? = primitive("target")?.content

private fun JsonObject.target(): String =
    targetOrNull() ?: throw ToolError("\"target\" is required: a node id (number) or a testTag (string)")

private fun JsonObject.state(): InteractionState = when (val name = str("state")) {
    "hover" -> InteractionState.Hover
    "pressed" -> InteractionState.Pressed
    "focus" -> InteractionState.Focus
    else -> throw ToolError("\"state\" must be one of hover, pressed, focus; got \"$name\"")
}
