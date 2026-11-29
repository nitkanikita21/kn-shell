// ---------------------------------------------------------------------------
// One value a person can change: an arg of a story, or a control of the catalog's surroundings.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.core.arg

import dev.knshell.compose.Color

sealed class Arg<T>(
    /** What code and tools call it: the name of the property that declares it. */
    val name: String,
    val default: T,
    /** What the panel calls it; the [name] unless the declaration says otherwise. */
    title: String?,
    /** One line under the control that explains it. */
    val hint: String?,
) {
    val title: String = title ?: name

    class Text(name: String, default: String, title: String? = null, hint: String? = null) :
        Arg<String>(name, default, title, hint)

    class Flag(name: String, default: Boolean, title: String? = null, hint: String? = null) :
        Arg<Boolean>(name, default, title, hint)

    class Choice<E>(name: String, val options: List<E>, default: E, title: String? = null, hint: String? = null) :
        Arg<E>(name, default, title, hint)

    class IntNum(name: String, default: Int, val range: IntRange, title: String? = null, hint: String? = null) :
        Arg<Int>(name, default, title, hint)

    class FloatNum(
        name: String,
        default: Float,
        val range: ClosedFloatingPointRange<Float>,
        title: String? = null,
        hint: String? = null,
    ) : Arg<Float>(name, default, title, hint)

    /** An opaque colour, picked from the [swatches] or typed as `#RRGGBB`. */
    class Paint(
        name: String,
        default: Color,
        val swatches: List<Color> = emptyList(),
        title: String? = null,
        hint: String? = null,
    ) : Arg<Color>(name, default, title, hint)
}
