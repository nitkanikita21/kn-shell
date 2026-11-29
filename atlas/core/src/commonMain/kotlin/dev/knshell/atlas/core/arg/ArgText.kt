// ---------------------------------------------------------------------------
// Values of args as text: what the memory file keeps and what a colour field shows and reads.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.core.arg

import dev.knshell.compose.Color

/** `#RRGGBB`, in capitals. */
fun hexOf(color: Color): String = "#" + listOf(color.r, color.g, color.b)
    .joinToString("") { it.coerceIn(0, 255).toString(16).padStart(2, '0') }
    .uppercase()

/** The colour of `#RRGGBB` or `RRGGBB` in either case, or `null` for anything else. */
fun colorOf(text: String): Color? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 || digits.any { it.digitToIntOrNull(16) == null }) return null
    return Color.hex(digits.toLong(16))
}

/** [value] of this arg as [parse] reads it back. */
fun <T> Arg<T>.format(value: T): String = if (this is Arg.Paint) hexOf(value as Color) else value.toString()

/** The value [text] stands for, or `null` when this arg cannot take it. */
@Suppress("UNCHECKED_CAST")
fun <T> Arg<T>.parse(text: String): T? = when (this) {
    is Arg.Text -> text
    is Arg.Flag -> text.toBooleanStrictOrNull()
    is Arg.Choice<*> -> options.firstOrNull { it.toString().equals(text, ignoreCase = true) }
    is Arg.IntNum -> text.toIntOrNull()?.takeIf { it in range }
    is Arg.FloatNum -> text.toFloatOrNull()?.takeIf { it in range }
    is Arg.Paint -> colorOf(text)
} as T?
