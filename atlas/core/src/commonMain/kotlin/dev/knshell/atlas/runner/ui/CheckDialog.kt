// ---------------------------------------------------------------------------
// The question before a check of everything: it takes minutes, so a stray click must not start it.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.Composable
import dev.knshell.atlas.runner.AtlasHostService
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.GoldenReport
import dev.knshell.compose.Align
import dev.knshell.compose.Box
import dev.knshell.compose.Color
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Portal
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.background
import dev.knshell.compose.expand
import dev.knshell.compose.extraBold
import dev.knshell.compose.padding
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor

/** What is behind the question, dimmed and out of reach of the pointer. */
private val Shade = Color(0, 0, 0, 0.6f)

/**
 * What the check takes: the pictures and minutes of the last run of everything, or, before there was
 * one, only how many stories and cells there are.
 */
internal fun checkCost(report: GoldenReport?, cases: Int): String {
    val last = report?.takeIf { it.seconds > 0 } ?: return "варіантів stories: $cases"
    return "знімків: ${last.cases.count { it.status != CaseStatus.Orphan }}, ${about(last.seconds)}"
}

@Composable
internal fun CheckDialog(service: AtlasHostService, golden: GoldenController) {
    Portal {
        Box(Modifier.expand().background(Shade, transitionMs = 0).testTag("confirm:shade")) {
            val card = with(AtlasTheme) {
                Modifier.expand().align(Align.Center).background(panel, transitionMs = 0).framed().padding(all = 16)
            }
            Column(spacing = 10, modifier = card.testTag("confirm")) {
                val text = with(AtlasTheme) { Modifier.themedText() }
                Label("Перевірити всі знімки?", align = 0f, modifier = text.extraBold())
                Label(checkCost(golden.report, service.caseCount), align = 0f, modifier = text.testTag("confirm:cost"))
                Label(
                    "Enter — почати, Escape — скасувати",
                    align = 0f,
                    modifier = text.textColor(AtlasTheme.dim, transitionMs = 0),
                )
                Row(spacing = 8, modifier = Modifier.align(h = Align.End)) {
                    ActionButton("Скасувати", "confirm:cancel") { service.view.confirmingCheck = false }
                    ActionButton("Почати", "confirm:start", active = true) {
                        service.view.confirmingCheck = false
                        service.startCheck(golden)
                    }
                }
            }
        }
    }
}
