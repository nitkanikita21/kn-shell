// ---------------------------------------------------------------------------
// How args are declared, the same for a group of stories and for the controls of the surroundings:
// `val size by enum(Size.Medium)`, or with a title of its own, `val radius by int("Corners", 8, 0..24)`.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.dsl

import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.ArgItem
import dev.knshell.compose.Color
import kotlin.enums.enumEntries
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty

/** The delegate of one declared arg. */
typealias ArgDelegate<A> = PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, A>>

@AtlasDsl
abstract class ArgsBuilder internal constructor(
    /** What errors call the place of the declaration. */
    private val owner: String,
) {
    internal val args = mutableListOf<Arg<*>>()
    internal val items = mutableListOf<ArgItem>()

    private fun <A : Arg<*>> declare(make: (String) -> A): ArgDelegate<A> =
        PropertyDelegateProvider { _, property ->
            val arg = make(property.name)
            check(args.none { it.name == arg.name }) { "[$owner] duplicate arg '${arg.name}'" }
            args += arg
            items += ArgItem.Control(arg)
            ReadOnlyProperty { _, _ -> arg }
        }

    /** Text. A [hint] needs a title here, which tells it apart from the default. */
    fun string(default: String): ArgDelegate<Arg.Text> = declare { Arg.Text(it, default) }

    fun string(title: String, default: String, hint: String? = null): ArgDelegate<Arg.Text> =
        declare { Arg.Text(it, default, title, hint) }

    fun boolean(default: Boolean, hint: String? = null): ArgDelegate<Arg.Flag> =
        declare { Arg.Flag(it, default, hint = hint) }

    fun boolean(title: String, default: Boolean, hint: String? = null): ArgDelegate<Arg.Flag> =
        declare { Arg.Flag(it, default, title, hint) }

    fun <E> choice(options: List<E>, default: E, hint: String? = null): ArgDelegate<Arg.Choice<E>> =
        declare { choiceArg(it, options, default, null, hint) }

    fun <E> choice(title: String, options: List<E>, default: E, hint: String? = null): ArgDelegate<Arg.Choice<E>> =
        declare { choiceArg(it, options, default, title, hint) }

    private fun <E> choiceArg(name: String, options: List<E>, default: E, title: String?, hint: String?): Arg.Choice<E> {
        require(default in options) { "[$owner] '$name' default $default is not one of $options" }
        return Arg.Choice(name, options, default, title, hint)
    }

    inline fun <reified E : Enum<E>> enum(default: E, hint: String? = null): ArgDelegate<Arg.Choice<E>> =
        choice(enumEntries<E>(), default, hint)

    inline fun <reified E : Enum<E>> enum(title: String, default: E, hint: String? = null): ArgDelegate<Arg.Choice<E>> =
        choice(title, enumEntries<E>(), default, hint)

    fun int(default: Int, range: IntRange, hint: String? = null): ArgDelegate<Arg.IntNum> =
        declare { intArg(it, default, range, null, hint) }

    fun int(title: String, default: Int, range: IntRange, hint: String? = null): ArgDelegate<Arg.IntNum> =
        declare { intArg(it, default, range, title, hint) }

    private fun intArg(name: String, default: Int, range: IntRange, title: String?, hint: String?): Arg.IntNum {
        require(default in range) { "[$owner] '$name' default $default is outside $range" }
        return Arg.IntNum(name, default, range, title, hint)
    }

    fun float(default: Float, range: ClosedFloatingPointRange<Float>, hint: String? = null): ArgDelegate<Arg.FloatNum> =
        declare { floatArg(it, default, range, null, hint) }

    fun float(
        title: String,
        default: Float,
        range: ClosedFloatingPointRange<Float>,
        hint: String? = null,
    ): ArgDelegate<Arg.FloatNum> = declare { floatArg(it, default, range, title, hint) }

    private fun floatArg(
        name: String,
        default: Float,
        range: ClosedFloatingPointRange<Float>,
        title: String?,
        hint: String?,
    ): Arg.FloatNum {
        require(default in range) { "[$owner] '$name' default $default is outside $range" }
        return Arg.FloatNum(name, default, range, title, hint)
    }

    /** An opaque colour; [swatches] are the ones offered beside the field for any other. */
    fun color(default: Color, swatches: List<Color> = emptyList(), hint: String? = null): ArgDelegate<Arg.Paint> =
        declare { Arg.Paint(it, default, swatches, null, hint) }

    fun color(
        title: String,
        default: Color,
        swatches: List<Color> = emptyList(),
        hint: String? = null,
    ): ArgDelegate<Arg.Paint> = declare { Arg.Paint(it, default, swatches, title, hint) }

    /** Heads the controls declared after it; [docs] says what they have in common. */
    fun section(title: String, docs: String? = null) {
        items += ArgItem.Section(title, docs?.trimIndent()?.trim())
    }

    /** A paragraph of explanation, shown where it is declared. */
    fun docs(text: String) {
        items += ArgItem.Docs(text.trimIndent().trim())
    }
}
