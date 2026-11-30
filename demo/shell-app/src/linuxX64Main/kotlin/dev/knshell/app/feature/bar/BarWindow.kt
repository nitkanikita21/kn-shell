package dev.knshell.app.feature.bar

import dev.knshell.app.core.config.BarConfig
import dev.knshell.app.core.config.BarPosition
import dev.knshell.shell.BarAnchor
import dev.knshell.shell.BarWindowSpec
import dev.knshell.shell.ExclusiveZone
import dev.knshell.shell.Margins

/** The layer-shell window of this bar. The 4 px gap sits between the bar and the rest of the screen. */
fun BarConfig.toWindowSpec(): BarWindowSpec = when (position) {
    BarPosition.Top -> BarWindowSpec(
        width = -1,
        height = -1,
        anchors = setOf(BarAnchor.Top, BarAnchor.Left, BarAnchor.Right),
        margins = Margins(top = 0, left = 0, right = 0, bottom = 4),
        exclusiveZone = ExclusiveZone.Auto,
    )
    BarPosition.Bottom -> BarWindowSpec(
        width = -1,
        height = -1,
        anchors = setOf(BarAnchor.Bottom, BarAnchor.Left, BarAnchor.Right),
        margins = Margins(top = 4, left = 0, right = 0, bottom = 0),
        exclusiveZone = ExclusiveZone.Auto,
    )
}
