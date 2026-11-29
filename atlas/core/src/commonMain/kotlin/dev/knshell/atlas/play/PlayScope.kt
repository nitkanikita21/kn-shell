// ---------------------------------------------------------------------------
// `play { }`: what a user does to a story and what must be true afterwards. Runs in the golden run,
// against the story alone on the stage, with real key presses.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.play

import dev.knshell.compose.Key
import dev.knshell.inspect.InspectException
import dev.knshell.inspect.InspectNode
import dev.knshell.inspect.InteractionState

/** The steps of a story's `play` block. */
fun interface Play {
    suspend fun PlayScope.run()
}

/** One thing a script did or expected, as the report keeps it. */
data class PlayStep(
    val text: String,
    /** Why it did not hold; `null` when it did. */
    val error: String? = null,
    /** The name of the picture the step took. */
    val snapshot: String? = null,
    /** Whether the step did something to the story, rather than looked at it. */
    val action: Boolean = false,
    /** The testTag the step names. */
    val target: String? = null,
)

/** A step or an expectation of a play script did not hold. */
class PlayFailure(message: String) : Exception(message)

/** What a script drives: the running window. */
interface PlayDriver {
    /** The widgets on the stage, popups included. */
    fun tree(): InspectNode

    suspend fun settle()

    fun click(id: Int)

    fun focus(id: Int)

    fun setState(id: Int, state: InteractionState, on: Boolean)

    fun setText(id: Int, text: String)

    /** `null` when the run has no keyboard (it is not under headless-compositor). */
    fun press(key: Key, shift: Boolean, ctrl: Boolean, alt: Boolean, meta: Boolean)

    fun type(text: String)

    /** A picture of the stage, or of the widget [id] alone. */
    suspend fun snapshot(name: String, id: Int?)

    /**
     * The story as it is at the end of the moment [moment] (see [moments]), for watching the script
     * later. [highlight] is the widget the moment is about; `null` leaves that to the focus. Not
     * a golden picture, and nothing to fail on.
     */
    suspend fun frame(moment: Int, highlight: Int?) {}
}

/**
 * The scope of a `play` block. Targets are testTags. Every action waits until the UI settled, so an
 * expectation after it sees its result.
 */
class PlayScope internal constructor(private val driver: PlayDriver) {
    private var steps = 0
    private var last = "the start"

    /** What the script has done and expected so far, the step that failed last. */
    val log: List<PlayStep> get() = recorded
    private val recorded = mutableListOf<PlayStep>()

    /** What is being tried, for the step a failure is recorded as. */
    private var trying = "the script"

    /** Whether it acts on the story, and the testTag it names. */
    private var acting = false
    private var aiming: String? = null

    /** The widget of the last action, and of the expectation that failed. */
    private var acted: String? = null
    private var broken: String? = null

    /** The last moment a frame was taken of. */
    private var pictured = -1

    suspend fun press(
        key: Key,
        shift: Boolean = false,
        ctrl: Boolean = false,
        alt: Boolean = false,
        meta: Boolean = false,
    ) = step("press ${if (shift) "Shift+" else ""}${if (ctrl) "Ctrl+" else ""}${key.name}") {
        driver.press(key, shift, ctrl, alt, meta)
    }

    suspend fun type(text: String) = step("type \"$text\"") { driver.type(text) }

    suspend fun click(target: String) = step("click $target", target) { driver.click(find(target).id) }

    suspend fun focus(target: String) = step("focus $target", target) { driver.focus(find(target).id) }

    suspend fun hover(target: String) =
        step("hover $target", target) { driver.setState(find(target).id, InteractionState.Hover, true) }

    suspend fun setText(target: String, text: String) =
        step("set the text of $target", target) { driver.setText(find(target).id, text) }

    /** Waits for the UI to settle, for work a script did not start itself. */
    suspend fun settle() = driver.settle()

    /**
     * A golden picture at this point, named after the case and [name]: of the stage, or of the widget
     * tagged [target], which is the way to picture the content of a popup.
     */
    suspend fun snapshot(name: String, target: String? = null) {
        looking("snapshot «$name»", target)
        driver.snapshot(name, target?.let { find(it).id })
        recorded += PlayStep(trying, snapshot = name, target = target)
    }

    /** Assertions on the widget tagged [target]. */
    fun expect(target: String): Expectation {
        looking("expect $target", target)
        return Expectation(this, target, find(target))
    }

    fun expectAbsent(target: String) {
        looking("expect no $target", target)
        if (nodes().any { it.testTag == target }) fail("expected no $target")
        recorded += PlayStep(trying, target = target)
    }

    internal fun fail(message: String): Nothing {
        recorded += PlayStep(trying, error = message, action = acting, target = aiming)
        if (!acting) broken = aiming
        throw PlayFailure("after $last: $message")
    }

    /** Records an expectation, and fails it with [problem] when there is one. */
    internal fun expected(what: String, target: String, problem: String?) {
        looking(what, target)
        if (problem != null) fail(problem)
        recorded += PlayStep(what, target = target)
    }

    /** Takes the frame of the moment the script is at, once. The run calls it when a script ends. */
    internal suspend fun finish() {
        if (pictured >= steps) return
        pictured = steps
        val tag = broken ?: acted
        driver.frame(steps, tag?.let { wanted -> nodes().singleOrNull { it.testTag == wanted }?.id })
    }

    private fun looking(what: String, target: String?) {
        trying = what
        acting = false
        aiming = target
    }

    /** The focused widgets, named by their tag or type, for failure messages. */
    internal fun focusedNodes(): String = nodes().filter { it.focused }
        .joinToString { it.testTag ?: "an untagged ${it.type}${it.name?.let { name -> " \"$name\"" } ?: ""}" }
        .ifEmpty { "nothing" }

    private suspend fun step(what: String, target: String? = null, action: () -> Unit) {
        // The moment before ends here, with everything it waited for.
        finish()
        steps++
        last = "step $steps ($what)"
        trying = what
        acting = true
        aiming = target
        acted = target
        try {
            action()
        } catch (e: InspectException) {
            fail(e.message.orEmpty())
        }
        driver.settle()
        recorded += PlayStep(what, action = true, target = target)
    }

    private fun nodes(): List<InspectNode> {
        fun walk(node: InspectNode): List<InspectNode> = listOf(node) + node.children.flatMap(::walk)
        return walk(driver.tree())
    }

    private fun find(target: String): InspectNode {
        val all = nodes()
        val matches = all.filter { it.testTag == target }
        return matches.singleOrNull() ?: fail(
            if (matches.isEmpty()) {
                "nothing is tagged $target; tags: ${all.mapNotNull { it.testTag }.joinToString()}"
            } else {
                "${matches.size} widgets are tagged $target"
            },
        )
    }
}

/** Assertions on one widget as it was when `expect` was called. Each returns this, to chain them. */
class Expectation internal constructor(
    private val scope: PlayScope,
    private val target: String,
    private val node: InspectNode,
) {
    private fun check(what: String, expected: Any?, actual: Any?): Expectation {
        scope.expected(
            "expect $target: " + if (expected == null) "no $what" else "$what $expected",
            target,
            "$target: expected $what $expected, got $actual".takeIf { expected != actual },
        )
        return this
    }

    fun role(role: String) = check("role", role, node.role)

    fun name(name: String) = check("name", name, node.name)

    fun description(description: String?) = check("description", description, node.description)

    fun text(text: String) = check("text", text, node.text)

    fun focused(focused: Boolean = true): Expectation {
        scope.expected(
            "expect $target: " + if (focused) "focused" else "not focused",
            target,
            if (focused == node.focused) {
                null
            } else {
                "$target: expected focused $focused, got ${node.focused}; focus is on ${scope.focusedNodes()}"
            },
        )
        return this
    }

    fun enabled(enabled: Boolean = true) = check("enabled", enabled, node.sensitive)

    /** An ARIA state or value, such as `state("expanded", "true")`; `null` expects it to be absent. */
    fun state(name: String, value: String?) = check(name, value, node.states[name])

    fun selected(selected: Boolean = true) = state("selected", selected.toString())

    fun expanded(expanded: Boolean = true) = state("expanded", expanded.toString())

    /** `"true"`, `"false"` or `"mixed"`. */
    fun checked(checked: String = "true") = state("checked", checked)
}
