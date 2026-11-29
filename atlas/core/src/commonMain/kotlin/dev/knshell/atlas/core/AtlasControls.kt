// ---------------------------------------------------------------------------
// The surroundings of a catalog's stories and what can be changed about them: described by the
// catalog, shown and applied by the atlas.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.core

import androidx.compose.runtime.Composable
import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.ArgItem
import dev.knshell.atlas.core.arg.ArgSnapshot
import dev.knshell.atlas.core.arg.ArgValues

/** Surrounds a story with what the catalog needs around it, such as its theme, as the values say. */
typealias Surround = @Composable (values: ArgValues, story: @Composable () -> Unit) -> Unit

/**
 * Values the golden run records under a name: [values] over the defaults. The name is a directory of
 * the goldens and a button of the panel.
 */
class GoldenSet(val name: String, val values: ArgSnapshot)

/**
 * The controls of the surroundings of every story and canvas. The atlas adds no styling of its own:
 * it shows the controls, hands their values to [surround] and records goldens for each of the [sets].
 * Built with `controls { }`.
 */
class AtlasControls(
    val args: List<Arg<*>>,
    val items: List<ArgItem>,
    val sets: List<GoldenSet>,
    val surround: Surround,
)
