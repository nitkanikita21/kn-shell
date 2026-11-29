package dev.knshell.atlas.runner.ui

import dev.knshell.compose.pointerCursor
import dev.knshell.compose.onClick
import dev.knshell.icons.IconRef
import dev.knshell.compose.height
import dev.knshell.compose.background
import dev.knshell.compose.align
import dev.knshell.compose.Icon
import dev.knshell.compose.Button
import dev.knshell.compose.Align
import dev.knshell.atlas.runner.golden.STOPPED
import dev.knshell.atlas.runner.golden.CheckProgress
import dev.knshell.atlas.runner.ViewState
import androidx.compose.runtime.Composable
import dev.knshell.atlas.runner.golden.GoldenReport
import dev.knshell.atlas.runner.golden.differences
import dev.knshell.compose.Box
import dev.knshell.compose.minWidth
import dev.knshell.compose.weight
import dev.knshell.icons.lucide.Lucide
import dev.knshell.atlas.runner.golden.AcceptScope
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.acceptable
import dev.knshell.atlas.runner.golden.storyStatuses
import dev.knshell.atlas.runner.golden.summaryText
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Color
import dev.knshell.compose.hExpand
import dev.knshell.compose.padding
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor

/** Longest line of a message before it wraps, so that a long one does not widen the sidebar. */
private const val MESSAGE_CHARS = 28

/**
 * The head of the sidebar: the button that checks everything and under it the result of the last run
 * with what can be done about it. While a check runs, a glance at how far it is.
 */
@Composable
internal fun GoldenPanel(golden: GoldenController, view: ViewState) {
    val report = golden.report
    Column(
        spacing = 6,
        modifier = with(AtlasTheme) {
            Modifier.hExpand().hairline(setOf(BorderSide.Bottom)).padding(all = 8)
        }.testTag("golden:panel"),
    ) {
        if (golden.running) {
            Glance(golden.current) { view.showCheck = true }
        } else {
            WideButton("Перевірити всі знімки", "golden:check", Lucide.Play, enabled = golden.available) {
                view.confirmingCheck = true
            }
        }
        if (!golden.available) {
            Message("немає налаштувань: збери атлас через Gradle", AtlasTheme.dim, "golden:unavailable")
        }
        if (report != null && !golden.running) {
            Summary(report)
            report.message?.let { message ->
                // Stopping is what was asked for, not a failure.
                val color = if (message.startsWith(STOPPED)) AtlasTheme.changed else AtlasTheme.failed
                Message(message, color, "golden:message")
            }
            val stale = report.binary != golden.binaryStamp
            if (stale) {
                Message("звіт застарів: перевір знову", AtlasTheme.changed, "golden:stale")
            }
            if (report.environmentDiffers) {
                val changes = report.recorded!!.differencesTo(report.environment!!).joinToString("; ")
                Message("інше середовище: $changes", AtlasTheme.changed, "golden:environment")
            }
            val filterable = storyStatuses(report).isNotEmpty()
            val acceptable = report.acceptable(AcceptScope.All).isNotEmpty()
            if (filterable || acceptable) {
                val blocker = golden.blocker(AcceptScope.All)
                Row(spacing = 4, modifier = Modifier.hExpand()) {
                    if (filterable) {
                        ToolButton(
                            "лише змінені",
                            "golden:only-changed",
                            icon = Lucide.ListFilter,
                            active = golden.onlyChanged,
                        ) { golden.onlyChanged = !golden.onlyChanged }
                    }
                    Box(Modifier.weight())
                    if (acceptable) {
                        ToolButton(
                            "Прийняти все",
                            "golden:accept-all",
                            icon = Lucide.CheckCheck,
                            enabled = blocker == null,
                            color = AtlasTheme.accent,
                        ) { golden.take(AcceptScope.All) }
                    }
                }
                // A stale report already says why nothing can be accepted.
                if (acceptable && !stale) blocker?.let { Message(it, AtlasTheme.dim, "golden:blocker") }
            }
        }
        golden.problem?.let { Message(it, AtlasTheme.failed, "golden:problem") }
    }
}

/** A button across the whole panel, so that what it does fits into its words. */
@Composable
private fun WideButton(text: String, tag: String, icon: IconRef, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) AtlasTheme.fg else AtlasTheme.dim
    Button(
        modifier = with(AtlasTheme) { Modifier.themedButton() }.hExpand().testTag(tag),
        onClick = { if (enabled) onClick() },
    ) {
        Row(spacing = 6, modifier = Modifier.align(Align.Center)) {
            Icon(icon, Modifier.align(v = Align.Center), size = 14, color = tint, transitionMs = 0)
            Label(text, modifier = with(AtlasTheme) { Modifier.themedText().textColor(tint, transitionMs = 0) })
        }
    }
}

private const val BAR_HEIGHT = 6

/** How far the running check is, in two lines that lead to its screen. */
@Composable
private fun Glance(check: CheckProgress?, onOpen: () -> Unit) {
    Column(
        spacing = 4,
        modifier = Modifier.hExpand().pointerCursor().onClick(onOpen).testTag("golden:running"),
    ) {
        Message(
            if (check == null) "Перевірка: запуск…" else "Перевірка: ${check.done} / ${check.total}",
            AtlasTheme.accent,
            "golden:running-text",
        )
        check?.let { CheckBar(it, "golden:running-bar") }
    }
}

/** The share of a check that is done, as a bar. */
@Composable
internal fun CheckBar(check: CheckProgress, tag: String) {
    Row(
        modifier = Modifier.hExpand().height(BAR_HEIGHT)
            .background(AtlasTheme.line2, radius = AtlasTheme.RADIUS, transitionMs = 0)
            .testTag(tag),
    ) {
        // A share of nothing takes no weight at all.
        if (check.done > 0) {
            Box(
                Modifier.weight(check.done.toDouble())
                    .background(AtlasTheme.accent, radius = AtlasTheme.RADIUS, transitionMs = 0),
            )
        }
        if (check.done < check.total) Box(Modifier.weight((check.total - check.done).toDouble()))
    }
}

/** A duration roughly: `≈ 40 с`, `≈ 6 хв`. */
internal fun about(seconds: Long): String =
    if (seconds < 90) "≈ $seconds с" else "≈ ${(seconds + 30) / 60} хв"

/** One line per kind of difference, marked as the stories in the tree are. */
@Composable
private fun Summary(report: GoldenReport) {
    Column(spacing = 2, modifier = Modifier.testTag("golden:summary")) {
        val found = differences(report)
        if (found.isEmpty()) {
            Message("✓ ${summaryText(report)}", AtlasTheme.accent, "golden:clean")
        }
        Differences(found)
    }
}

@Composable
internal fun Differences(found: List<Pair<CaseStatus, String>>) {
    Column(spacing = 2) {
        found.forEach { (status, text) ->
            val (mark, color) = status.badge()
            Row(spacing = 6) {
                Label(mark, modifier = with(AtlasTheme) { Modifier.minWidth(10).themedText().textColor(color, transitionMs = 0) })
                Label(text, align = 0f, modifier = with(AtlasTheme) { Modifier.themedText() })
            }
        }
    }
}

@Composable
internal fun Message(text: String, color: Color, tag: String) {
    Label(
        text,
        modifier = with(AtlasTheme) { Modifier.themedText().textColor(color, transitionMs = 0) }.testTag(tag),
        wrap = true,
        align = 0f,
        maxWidthChars = MESSAGE_CHARS,
    )
}

/** The mark of a story in the tree. */
internal fun CaseStatus.badge(): Pair<String, Color> = when (this) {
    CaseStatus.Changed -> "●" to AtlasTheme.changed
    CaseStatus.New -> "+" to AtlasTheme.accent
    CaseStatus.Error -> "✕" to AtlasTheme.failed
    CaseStatus.PlayFailed -> "▷" to AtlasTheme.failed
    CaseStatus.Orphan -> "?" to AtlasTheme.dim
    CaseStatus.Same -> "" to AtlasTheme.dim
}
