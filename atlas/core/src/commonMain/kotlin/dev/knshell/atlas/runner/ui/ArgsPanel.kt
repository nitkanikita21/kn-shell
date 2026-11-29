// ---------------------------------------------------------------------------
// The right-hand column of the atlas: the controls of the surroundings, which the whole atlas
// shares, and under them the args of the open story. Each part resets to its defaults. Width comes
// from the caller via `modifier`.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.atlas.core.AtlasControls
import dev.knshell.atlas.core.arg.ArgItem
import dev.knshell.atlas.core.arg.LiveArgs
import dev.knshell.atlas.runner.AtlasHostService
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Box
import dev.knshell.compose.Button
import dev.knshell.compose.Column
import dev.knshell.compose.Flow
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Scroll
import dev.knshell.compose.background
import dev.knshell.compose.bold
import dev.knshell.compose.fillWidth
import dev.knshell.compose.hExpand
import dev.knshell.compose.minHeight
import dev.knshell.compose.padding
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor
import dev.knshell.compose.weight

/** The args of the open story, as the panel lists them. */
internal class StoryPanel(val items: List<ArgItem>, val live: LiveArgs, val docs: String?)

/** [story] is `null` where there are no args to show, as on a canvas. */
@Composable
internal fun ArgsPanel(service: AtlasHostService, story: StoryPanel?, modifier: Modifier = Modifier) {
    with(AtlasTheme) {
        Column(
            modifier = modifier
                .testTag("args-panel")
                .background(panel, transitionMs = 0)
                .padding(all = 10)
                .hairline(setOf(BorderSide.Left)),
        ) {
            Scroll(modifier = Modifier.weight(1.0).fillWidth()) {
                Column(spacing = 14, modifier = Modifier.hExpand()) {
                    service.controls?.let { SurroundingsPart(service, it) }
                    if (service.controls != null && story != null) {
                        Box(Modifier.hExpand().minHeight(1).background(line, transitionMs = 0))
                    }
                    story?.let { StoryPart(it) }
                }
            }
        }
    }
}

/** The golden sets as buttons, the controls and a way back to the defaults. */
@Composable
private fun SurroundingsPart(service: AtlasHostService, controls: AtlasControls) {
    Column(spacing = 10, modifier = Modifier.hExpand().testTag("controls")) {
        Heading("Environment")
        if (controls.sets.isNotEmpty()) {
            val active = service.activeSet
            // In a well, so that the ones not in effect read as buttons too.
            val well = with(AtlasTheme) {
                Modifier.hExpand().background(input, radius = RADIUS, transitionMs = 0).framed().padding(all = 2)
            }
            Flow(spacing = 4, modifier = well) {
                controls.sets.forEach { set ->
                    key(set) {
                        ToolButton(set.name, "set:${set.name}", active = set === active) { service.apply(set) }
                    }
                }
            }
        }
        ArgControls(controls.items, service.settings, "control")
        Reset("reset", "controls:reset") { service.settings.reset() }
    }
}

@Composable
private fun StoryPart(story: StoryPanel) {
    Column(spacing = 10, modifier = Modifier.hExpand()) {
        story.docs?.let { Explanation(it, Modifier.testTag("docs")) }
        Heading("args")
        if (story.items.isEmpty()) {
            Label("no args", align = 0f, modifier = with(AtlasTheme) { Modifier.themedText().textColor(dim, transitionMs = 0) })
        } else {
            ArgControls(story.items, story.live, "arg")
        }
        Reset("Reset", "reset") { story.live.reset() }
    }
}

@Composable
private fun Heading(text: String) {
    Label(text, align = 0f, modifier = with(AtlasTheme) { Modifier.themedText().bold() })
}

@Composable
private fun Reset(text: String, tag: String, onClick: () -> Unit) {
    Button(text, modifier = with(AtlasTheme) { Modifier.themedButton() }.testTag(tag), onClick = onClick)
}
