// ---------------------------------------------------------------------------
// The screen of a check: how far it is and what it looks at while it runs, what it found while it
// runs and after.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.atlas.runner.AtlasHostService
import dev.knshell.atlas.runner.golden.CaseResult
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.CheckProgress
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.STOPPED
import dev.knshell.atlas.runner.golden.differences
import dev.knshell.atlas.runner.golden.summaryText
import dev.knshell.compose.Align
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Box
import dev.knshell.compose.Color
import dev.knshell.compose.Column
import dev.knshell.compose.Flow
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.Scroll
import dev.knshell.compose.align
import dev.knshell.compose.background
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.compose.height
import dev.knshell.compose.onClick
import dev.knshell.compose.padding
import dev.knshell.compose.pointerCursor
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor
import dev.knshell.compose.weight
import dev.knshell.icons.lucide.Lucide

/** The room for the picture being looked at. */
private const val NOW_WIDTH = 720
private const val NOW_HEIGHT = 360

/** A picture up to this size is looked at twice its size. */
private const val SMALL_WIDTH = 360
private const val SMALL_HEIGHT = 180

/** The room for a script that runs: its moments and the story. */
private const val SCRIPT_HEIGHT = 580

private const val THUMB_WIDTH = 220
private const val THUMB_HEIGHT = 130

/** More differences than this are only counted: the tree leads to each of them. */
private const val SHOWN = 60

private const val CAPTION_CHARS = 30

@Composable
internal fun CheckScreen(service: AtlasHostService, golden: GoldenController, modifier: Modifier) {
    val check = golden.current
    Column(modifier = modifier.background(AtlasTheme.stage, transitionMs = 0).testTag("check")) {
        Bar(service, golden)
        Scroll(modifier = Modifier.weight().hExpand()) {
            Column(spacing = 18, modifier = Modifier.hExpand().align(v = Align.Start).padding(all = 16)) {
                golden.problem?.let { Line(it, AtlasTheme.failed, "check:problem") }
                if (golden.running) {
                    if (check == null) {
                        Line("запуск…", AtlasTheme.dim, "golden:progress")
                    } else {
                        Progress(check)
                        Now(golden, check)
                        Found(service, golden, check.differing, check.output, check.density)
                    }
                } else {
                    Outcome(service, golden)
                }
            }
        }
    }
}

@Composable
private fun Bar(service: AtlasHostService, golden: GoldenController) {
    val view = service.view
    Row(
        spacing = 8,
        modifier = with(AtlasTheme) {
            Modifier.hExpand().background(panel, transitionMs = 0).hairline(setOf(BorderSide.Bottom))
                .padding(horizontal = 8, vertical = 4)
        },
    ) {
        ToolButton(
            "",
            "view:sidebar",
            icon = Lucide.PanelLeft,
            color = if (view.sidebarHidden) AtlasTheme.accent else AtlasTheme.dim,
        ) { view.sidebarHidden = !view.sidebarHidden }
        Label("Перевірка", modifier = chromeLabel(AtlasTheme.fg).extraBold().align(v = Align.Center))
        Label(
            golden.lastFilter ?: "усі знімки",
            align = 0f,
            ellipsize = true,
            modifier = chromeLabel(AtlasTheme.dim).weight().align(v = Align.Center).testTag("check:subject"),
        )
        if (golden.running) {
            ToolButton("Зупинити", "golden:stop", icon = Lucide.Square) { golden.stop() }
        } else {
            ToolButton("Закрити", "check:close", icon = Lucide.X) { view.showCheck = false }
        }
    }
}

@Composable
private fun Progress(check: CheckProgress) {
    Column(spacing = 6, modifier = Modifier.hExpand()) {
        CheckBar(check, "golden:bar")
        val left = check.secondsLeft?.let { " · ще ${about(it)}" }.orEmpty()
        Line("${check.done} / ${check.total}$left", AtlasTheme.fg, "golden:progress")
        if (check.found.isEmpty()) {
            Line("поки без відмінностей", AtlasTheme.dim, "golden:found")
        } else {
            Differences(check.found)
        }
    }
}

/** What the check is looking at: a script as it goes, else the picture it took last. */
@Composable
private fun Now(golden: GoldenController, check: CheckProgress) {
    val script = check.moment
    if (script != null) {
        Column(spacing = 6, modifier = Modifier.hExpand()) {
            Line(caption(script.case.id, script.case.story), AtlasTheme.fg, "golden:latest-caption")
            LiveMoments(
                golden,
                check.output,
                script,
                with(AtlasTheme) { Modifier.hExpand().height(SCRIPT_HEIGHT).framed() },
            )
        }
        return
    }
    val shot = check.latest ?: return
    Column(spacing = 6, modifier = Modifier.hExpand()) {
        Line(caption(shot.id, shot.story), AtlasTheme.fg, "golden:latest-caption")
        val small = shot.width <= SMALL_WIDTH * check.density && shot.height <= SMALL_HEIGHT * check.density
        Box(with(AtlasTheme) { Modifier.framed() }.align(h = Align.Start).testTag("golden:latest")) {
            ShotImage(
                golden,
                shot.path,
                shot.width,
                shot.height,
                check.density,
                zoom = if (small) 2 else 1,
                maxWidth = NOW_WIDTH,
                maxHeight = NOW_HEIGHT,
            )
        }
    }
}

/** How the check that ended went. */
@Composable
private fun Outcome(service: AtlasHostService, golden: GoldenController) {
    val report = golden.report
    if (report == null) {
        Line("ще нічого не перевірено", AtlasTheme.dim, "check:summary")
        return
    }
    val filter = golden.lastFilter
    // The report holds the whole catalog; the screen is about what was asked.
    val asked = report.cases.filter { filter == null || it.isNamed(filter) }
    val checked = report.copy(cases = asked, total = asked.size, finished = true)
    Column(spacing = 6, modifier = Modifier.hExpand()) {
        val clean = differences(checked).isEmpty()
        Line(
            (if (clean) "✓ " else "") + summaryText(checked),
            if (clean) AtlasTheme.accent else AtlasTheme.changed,
            "check:summary",
        )
        report.message?.let {
            Line(it, if (it.startsWith(STOPPED)) AtlasTheme.changed else AtlasTheme.failed, "check:message")
        }
    }
    Found(service, golden, asked.filter { it.status != CaseStatus.Same }, report.output, report.density)
}

/** Whether [filter] of a check names this case: its group, its story or the case itself. */
private fun CaseResult.isNamed(filter: String): Boolean = listOf(story, story.substringBefore('/'), id.substringBefore('@'))
    .any { it.equals(filter, ignoreCase = true) }

/** The differing cases as small pictures, each leading to where its difference is. */
@Composable
private fun Found(
    service: AtlasHostService,
    golden: GoldenController,
    cases: List<CaseResult>,
    output: String,
    density: Int,
) {
    if (cases.isEmpty()) return
    Column(spacing = 8, modifier = Modifier.hExpand()) {
        Line("Відмінності: ${cases.size}", AtlasTheme.fg, "check:count", bold = true)
        Flow(spacing = 12, modifier = Modifier.hExpand()) {
            cases.take(SHOWN).forEach { case -> key(case.id) { Thumbnail(service, golden, case, output, density) } }
        }
        if (cases.size > SHOWN) Line("і ще ${cases.size - SHOWN}", AtlasTheme.dim, "check:more")
    }
}

@Composable
private fun Thumbnail(
    service: AtlasHostService,
    golden: GoldenController,
    case: CaseResult,
    output: String,
    density: Int,
) {
    Column(
        spacing = 4,
        modifier = with(AtlasTheme) {
            Modifier.framed().padding(all = 8).align(h = Align.Start, v = Align.Start).pointerCursor()
                .onClick { service.openDifference(case) }
                .testTag("check:diff:${case.id}")
        },
    ) {
        // Only a picture that differs was written out.
        if (case.status == CaseStatus.Changed || case.status == CaseStatus.New) {
            ShotImage(
                golden,
                "$output/${case.actualFile}",
                case.width,
                case.height,
                density,
                maxWidth = THUMB_WIDTH,
                maxHeight = THUMB_HEIGHT,
            )
        }
        val (mark, color) = case.status.badge()
        Row(spacing = 6) {
            Label(mark, modifier = chromeLabel(color))
            Label(
                caption(case.id, case.story),
                align = 0f,
                ellipsize = true,
                maxWidthChars = CAPTION_CHARS,
                modifier = chromeLabel(AtlasTheme.dim),
            )
        }
    }
}

/** `Set/Group/Entry` reads better with the story first. */
private fun caption(id: String, story: String): String {
    val set = id.substringBefore(story, "").trimEnd('/')
    val rest = id.substringAfter(story, "").trim('/')
    return listOf(story, set, rest).filter { it.isNotEmpty() }.joinToString(" · ")
}

@Composable
private fun Line(text: String, color: Color, tag: String, bold: Boolean = false) {
    Label(
        text,
        align = 0f,
        wrap = true,
        modifier = chromeLabel(color).then(if (bold) Modifier.extraBold() else Modifier).testTag(tag),
    )
}

private fun chromeLabel(color: Color): Modifier =
    with(AtlasTheme) { Modifier.themedText().textColor(color, transitionMs = 0) }
