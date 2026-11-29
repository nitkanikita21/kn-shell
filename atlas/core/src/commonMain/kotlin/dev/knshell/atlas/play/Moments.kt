// ---------------------------------------------------------------------------
// The log of a script as it is watched: one moment per action, with what was expected after it.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.play

/** The start of a script, or one of its actions, and what followed until the next one. */
class Moment(
    /** 0 for the start, then the number of the action. */
    val number: Int,
    /** `null` for the start. */
    val action: PlayStep?,
    val checks: List<PlayStep>,
) {
    /** Why the script stopped here, if it did. */
    val error: String? get() = action?.error ?: checks.firstNotNullOfOrNull { it.error }
}

/** [steps] by moments. There is always a start, even when the script begins with an action. */
fun moments(steps: List<PlayStep>): List<Moment> {
    val found = mutableListOf<Moment>()
    var action: PlayStep? = null
    var checks = mutableListOf<PlayStep>()
    fun close() {
        found += Moment(found.size, action, checks)
    }
    steps.forEach { step ->
        if (step.action) {
            close()
            action = step
            checks = mutableListOf()
        } else {
            checks += step
        }
    }
    close()
    return found
}

private val KEY_SIGNS = mapOf("Up" to "↑", "Down" to "↓", "Left" to "←", "Right" to "→", "Escape" to "Esc")

/** A few characters for what [moment] did, as its key cap shows it. */
fun momentCap(moment: Moment): String {
    val text = moment.action?.text ?: return "старт"
    return when {
        text.startsWith("press ") -> {
            val parts = text.removePrefix("press ").split('+')
            val held = parts.dropLast(1).joinToString("") { if (it == "Shift") "⇧ " else "$it+" }
            held + (KEY_SIGNS[parts.last()] ?: parts.last())
        }
        text.startsWith("type ") -> "ввід"
        text.startsWith("click ") -> "клік"
        text.startsWith("focus ") -> "фокус"
        text.startsWith("hover ") -> "наведення"
        text.startsWith("set the text ") -> "текст"
        else -> text
    }
}
