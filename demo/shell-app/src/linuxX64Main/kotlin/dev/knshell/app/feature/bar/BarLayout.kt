package dev.knshell.app.feature.bar

import androidx.compose.runtime.Composable
import dev.knshell.compose.CenterBox
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.centerV
import dev.knshell.compose.fillWidth
import dev.knshell.compose.inputRegion
import dev.knshell.compose.radius

/**
 * The bar: one surface, three islands placed by CenterBox (start, centre, end).
 * A null section renders no island at all.
 */
@Composable
fun BarLayout(
    start: (@Composable () -> Unit)?,
    center: (@Composable () -> Unit)?,
    end: (@Composable () -> Unit)?,
) {
    // ONE bar surface, three islands. Three separate bar windows would each claim their own
    // exclusive zone, so the compositor stacks them — one under another instead of
    // left / center / right. `CenterBox` places the islands on one surface instead.
    CenterBox(
        modifier = Modifier.fillWidth(),
        start = { Section(start, Modifier.inputRegion().radius(0, 0, null, 0)) },
        center = { Section(center, Modifier.inputRegion().radius(0, 0, null, null)) },
        end = { Section(end, Modifier.inputRegion().radius(0, 0, 0, null)) },
    )
}

/** One island around [content]; nothing at all when [content] is null. */
@Composable
private fun Section(content: (@Composable () -> Unit)?, modifier: Modifier) {
    if (content == null) return
    Island(modifier) {
        Row(8, modifier = Modifier.centerV()) {
            content()
        }
    }
}
