// ---------------------------------------------------------------------------
// `controls { }`: the controls of the surroundings of a catalog, the sets of values its goldens are
// recorded in, and what the values do.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.dsl

import dev.knshell.atlas.core.AtlasControls
import dev.knshell.atlas.core.GoldenSet
import dev.knshell.atlas.core.Surround
import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.ArgSnapshot
import dev.knshell.atlas.core.arg.format
import dev.knshell.atlas.core.arg.parse

/**
 * The controls of a catalog's surroundings:
 *
 * ```kotlin
 * val look = controls {
 *     section("Theme")
 *     val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
 *     val radius by int("Corners", 8, 0..24, hint = "0 gives square corners")
 *
 *     golden("Dark") { mode set "Dark" }
 *     golden("Light") { mode set "Light" }
 *
 *     wrap { v, story -> MyTheme(v[mode], v[radius]) { story() } }
 * }
 * ```
 *
 * Without any `golden` the goldens are recorded once, with the defaults.
 */
fun controls(build: ControlsBuilder.() -> Unit): AtlasControls = ControlsBuilder().apply(build).build()

class ControlsBuilder internal constructor() : ArgsBuilder("controls") {
    private val sets = mutableListOf<GoldenSet>()
    private var surround: Surround? = null

    /** Records goldens in the values [set] gives, over the defaults, under the directory [name]. */
    fun golden(name: String, set: GoldenSetBuilder.() -> Unit = {}) {
        require(name.isNotBlank()) { "[controls] a golden set needs a name" }
        require(sets.none { it.name.equals(name, ignoreCase = true) }) {
            "[controls] duplicate golden set '$name' (names are case-insensitive)"
        }
        val builder = GoldenSetBuilder(name).apply(set)
        sets += GoldenSet(name, ArgSnapshot(builder.values))
    }

    /** What the values do: [surround] puts around a story whatever they ask for. */
    fun wrap(surround: Surround) {
        check(this.surround == null) { "[controls] wrap is declared twice" }
        this.surround = surround
    }

    @AtlasDsl
    inner class GoldenSetBuilder internal constructor(private val setName: String) {
        internal val values = mutableMapOf<Arg<*>, Any?>()

        /** In this set the control has [value]. */
        infix fun <T> Arg<T>.set(value: T) {
            require(this in this@ControlsBuilder.args) { "[controls] golden '$setName' sets '$name', which is not a control here" }
            require(parse(format(value)) != null) { "[controls] golden '$setName': '$name' cannot be $value" }
            values[this] = value
        }
    }

    internal fun build(): AtlasControls = AtlasControls(
        args.toList(),
        items.toList(),
        sets.toList(),
        checkNotNull(surround) { "[controls] no wrap { values, story -> }: the controls would do nothing" },
    )
}
