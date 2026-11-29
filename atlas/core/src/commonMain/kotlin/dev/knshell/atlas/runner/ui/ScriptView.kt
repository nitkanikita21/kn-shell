// ---------------------------------------------------------------------------
// The player of a story's `play` script, as the latest check ran it: the moments in a list and on a
// timeline, the story as it looked at the chosen one, and what was expected of it there. Keys can
// only be pressed on the private display of a check, so the window shows a run and does not perform
// one itself.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import dev.knshell.compose.PixelLayer
import dev.knshell.compose.PixelImage
import dev.knshell.atlas.runner.golden.LiveRun
import dev.knshell.atlas.runner.golden.LiveControl
import dev.knshell.atlas.runner.golden.LiveMoment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import dev.knshell.atlas.core.GoldenSet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import dev.knshell.atlas.core.entry.StoryEntry
import dev.knshell.atlas.play.Moment
import dev.knshell.atlas.play.PlayStep
import dev.knshell.atlas.play.momentCap
import dev.knshell.atlas.play.moments
import dev.knshell.atlas.runner.PlayerState
import dev.knshell.atlas.runner.golden.CaseResult
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.GoldenReport
import dev.knshell.atlas.runner.golden.PlayFrame
import dev.knshell.atlas.runner.golden.epochSeconds
import dev.knshell.compose.Align
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Box
import dev.knshell.compose.Button
import dev.knshell.compose.Color
import dev.knshell.compose.Column
import dev.knshell.compose.Flow
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.Scroll
import dev.knshell.compose.Stack
import dev.knshell.compose.align
import dev.knshell.compose.background
import dev.knshell.compose.border
import dev.knshell.compose.extraBold
import dev.knshell.compose.fillAll
import dev.knshell.compose.height
import dev.knshell.compose.hExpand
import dev.knshell.compose.hoverBackground
import dev.knshell.compose.margins
import dev.knshell.compose.minWidth
import dev.knshell.compose.onClick
import dev.knshell.compose.padding
import dev.knshell.compose.pointerCursor
import dev.knshell.compose.radius
import dev.knshell.compose.size
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor
import dev.knshell.compose.vExpand
import dev.knshell.compose.weight
import dev.knshell.compose.width
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.NodeBounds
import kotlinx.coroutines.delay

/** Longest line of a failure before it wraps. */
private const val ERROR_CHARS = 80

/** The width of the list of moments, and the height of what is expected at one. */
private const val LIST_WIDTH = 230
private const val CHECKS_HEIGHT = 150

/** How long a moment stays while the player moves by itself. */
private const val MOMENT_MS = 900L

/** The room around a frame, and between a widget and the outline around it. */
private const val FRAME_MARGIN = 24
private const val OUTLINE_GAP = 3

/**
 * The cases of [story] in [report] that ran its script, in the golden set [set]: one for a story,
 * one per combination for a matrix.
 */
internal fun scriptCases(report: GoldenReport?, story: String, set: String?): List<CaseResult> =
    report?.cases.orEmpty().filter { case ->
        case.story == story && '@' !in case.id && (case.steps.isNotEmpty() || case.status == CaseStatus.Error) &&
            (set == null || case.id.startsWith("$set/"))
    }

/** How long ago [seconds] before now was, in words. */
internal fun ago(seconds: Long): String = when {
    seconds < 60 -> "щойно"
    seconds < 3600 -> "${seconds / 60} хв тому"
    seconds < 86400 -> "${seconds / 3600} год тому"
    else -> "${seconds / 86400} дн тому"
}

/** Where the pictures of a frame go: a canvas of [width] by [height], everything shifted by [dx], [dy]. */
internal class FrameLayout(val dx: Int, val dy: Int, val width: Int, val height: Int)

/**
 * The smallest canvas that holds every layer of [frame] and the outline of its target; a popup may
 * start left of the story or above it.
 */
internal fun frameLayout(frame: PlayFrame): FrameLayout {
    val outline = frame.target?.let { outlineOf(it) }
    val all = frame.layers.map { it.bounds } + listOfNotNull(outline)
    if (all.isEmpty()) return FrameLayout(0, 0, 0, 0)
    val left = all.minOf { it.x }
    val top = all.minOf { it.y }
    return FrameLayout(
        dx = -left,
        dy = -top,
        width = all.maxOf { it.x + it.width } - left,
        height = all.maxOf { it.y + it.height } - top,
    )
}

private fun outlineOf(target: NodeBounds) = NodeBounds(
    target.x - OUTLINE_GAP,
    target.y - OUTLINE_GAP,
    target.width + 2 * OUTLINE_GAP,
    target.height + 2 * OUTLINE_GAP,
)

@Composable
internal fun ScriptView(
    golden: GoldenController,
    player: PlayerState,
    story: String,
    entry: StoryEntry,
    sets: List<GoldenSet>,
    /** The set whose recording is shown. */
    set: GoldenSet?,
    onSet: (GoldenSet) -> Unit,
    /** Runs its script paced: of the case named, or of the first. */
    onLive: (String?) -> Unit,
    modifier: Modifier,
) {
    val cases = scriptCases(golden.report, story, set?.name)
    Column(modifier = modifier.background(AtlasTheme.stage, transitionMs = 0).testTag("script")) {
        val watched = golden.live?.takeIf { it.story == story }
        if (watched != null) {
            LiveScript(golden, watched, Modifier.weight().fillAll())
        } else if (entry.play == null || cases.isEmpty()) {
            Empty(golden, entry, set?.name) { onLive(null) }
        } else {
            val shown = cases.firstOrNull { it.id == player.case }
                ?: cases.firstOrNull { case -> case.steps.any { it.error != null } }
                ?: cases.first()
            Head(golden, player, shown, sets, set, onSet) { onLive(shown.id) }
            if (cases.size > 1) Cases(player, cases, shown)
            val error = shown.error?.takeIf { shown.status == CaseStatus.Error }
            if (error != null) {
                Column(modifier = Modifier.hExpand().padding(all = 12)) { Failure(error) }
            } else {
                key(shown.id, shown.checkedAt) { Player(golden, player, shown, Modifier.weight().fillAll()) }
            }
        }
    }
}

/** What tells the case [id] from the others of [story]: its golden set and its cell. */
internal fun variantOf(id: String, story: String): String =
    id.replaceFirst(story, "").replace("//", "/").trim('/')

@Composable
private fun Empty(golden: GoldenController, entry: StoryEntry, variant: String?, onLive: () -> Unit) {
    Column(spacing = 10, modifier = Modifier.hExpand().align(v = Align.Start).padding(horizontal = 16, vertical = 12)) {
        if (entry.play == null) {
            Note("У цієї story немає сценарію play.", "script:none")
        } else {
            Note(
                "Сценарій ще не запускався. «Дивитися наживо» покаже його крок за кроком; " +
                    "«Перевірити story» вгорі порівняє всі її знімки з еталонами.",
                "script:never",
            )
            Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
                LiveButton(golden, variant, onLive)
            }
            golden.problem?.let { Note(it, "script:problem") }
        }
    }
}

@Composable
private fun Head(
    golden: GoldenController,
    player: PlayerState,
    case: CaseResult,
    sets: List<GoldenSet>,
    set: GoldenSet?,
    onSet: (GoldenSet) -> Unit,
    onLive: () -> Unit,
) {
    Row(
        spacing = 10,
        modifier = with(AtlasTheme) { Modifier.hExpand().hairline(setOf(BorderSide.Bottom)).padding(horizontal = 8, vertical = 4) },
    ) {
        if (sets.size > 1) {
            Segmented(
                options = sets,
                selected = set,
                title = { it.name },
                tag = { "script:set:${it.name}" },
                onSelect = onSet,
            )
        }
        val failed = moments(case.steps).firstOrNull { it.error != null }
        Label(
            when {
                failed != null -> "упав на кроці ${failed.number}"
                case.status == CaseStatus.Error -> "не відрендерилась"
                else -> "дій: ${case.steps.count { it.action }}, усе пройшло"
            },
            maxWidthChars = SUMMARY_CHARS,
            modifier = text(if (failed != null || case.status == CaseStatus.Error) AtlasTheme.failed else AtlasTheme.accent)
                .align(v = Align.Center).testTag("script:summary"),
        )
        val age = if (case.checkedAt == 0L) "" else "перевірено ${ago(epochSeconds() - case.checkedAt)}"
        val old = if (case.stale) " (попередня збірка)" else ""
        Label(
            age + old,
            align = 0f,
            maxWidthChars = SUMMARY_CHARS,
            modifier = text(AtlasTheme.dim).weight().align(v = Align.Center).testTag("script:when"),
        )
        Segmented(
            options = PICTURE_ZOOMS,
            selected = player.zoom,
            title = { "$it×" },
            tag = { "script:zoom:$it" },
            onSelect = { player.zoom = it },
        )
        golden.problem?.let { Label(it, modifier = text(AtlasTheme.failed).align(v = Align.Center)) }
        LiveButton(golden, variantOf(case.id, case.story), onLive)
    }
}

/** Which run of a matrix is watched; a mark tells the failed ones. */
@Composable
private fun Cases(player: PlayerState, cases: List<CaseResult>, shown: CaseResult) {
    Flow(spacing = 4, modifier = Modifier.hExpand().padding(horizontal = 8, vertical = 4)) {
        cases.forEach { case ->
            key(case.id) {
                val failed = case.status == CaseStatus.Error || case.steps.any { it.error != null }
                val name = case.id.removePrefix("${case.id.substringBefore(case.story)}${case.story}").trimStart('/')
                ToolButton(
                    (if (failed) "✕ " else "") + name.ifEmpty { case.id },
                    "script:case:${case.id}",
                    active = case === shown,
                    color = if (failed) AtlasTheme.failed else AtlasTheme.dim,
                ) { player.watch(case.id) }
            }
        }
    }
}

/** Shows the script of the variant [variant] as it runs. */
@Composable
private fun LiveButton(golden: GoldenController, variant: String?, onClick: () -> Unit) {
    ToolButton(
        if (variant.isNullOrEmpty()) "Дивитися наживо" else "Дивитися наживо: $variant",
        "script:live",
        icon = Lucide.Eye,
        enabled = golden.available && !golden.running,
        color = AtlasTheme.accent,
        onClick = onClick,
    )
}

/** How long a moment of a paced run stays, by the speed the user names. */
private val SPEEDS = listOf("0,5×" to 2 * LiveControl.NORMAL_DELAY_MS, "1×" to LiveControl.NORMAL_DELAY_MS, "2×" to LiveControl.NORMAL_DELAY_MS / 2)

/** The script as it runs: what was done so far, the story now and the controls of its pace. */
@Composable
private fun LiveScript(golden: GoldenController, run: LiveRun, modifier: Modifier) {
    val check = golden.current
    val moment = check?.moment
    Column(modifier = modifier.testTag("script:live-view")) {
        Row(
            spacing = 10,
            modifier = with(AtlasTheme) { Modifier.hExpand().hairline(setOf(BorderSide.Bottom)).padding(horizontal = 8, vertical = 4) },
        ) {
            val variant = variantOf(run.case, run.story)
            Label(
                if (variant.isEmpty()) "Наживо" else "Наживо: $variant",
                maxWidthChars = SUMMARY_CHARS,
                modifier = text(AtlasTheme.accent).extraBold().align(v = Align.Center).testTag("script:live:subject"),
            )
            ToolButton(
                if (run.control.paused) "Продовжити" else "Пауза",
                "script:live:pause",
                icon = if (run.control.paused) Lucide.Play else Lucide.Pause,
                active = run.control.paused,
            ) { golden.pause() }
            ToolButton("Наступний крок", "script:live:next", icon = Lucide.SkipForward) { golden.next() }
            Box(Modifier.weight())
            Label("Швидкість", modifier = text(AtlasTheme.dim).align(v = Align.Center))
            Segmented(
                options = SPEEDS,
                selected = SPEEDS.firstOrNull { it.second == run.control.delayMs },
                title = { it.first },
                tag = { "script:live:speed:${it.second}" },
                onSelect = { golden.pace(it.second) },
            )
            ToolButton("Зупинити", "script:live:stop", icon = Lucide.Square) { golden.stop() }
        }
        if (check == null || moment == null) {
            Column(modifier = Modifier.hExpand().padding(all = 16)) { Note("запуск…", "script:live:starting") }
        } else {
            LiveMoments(golden, check.output, moment, Modifier.weight().fillAll())
        }
    }
}

/** The moments a running script has been through, and the story at the one it is at. */
@Composable
internal fun LiveMoments(golden: GoldenController, output: String, live: LiveMoment, modifier: Modifier) {
    val case = live.case
    val frame = case.frames.firstOrNull() ?: return
    // The next action may be logged already; the picture is of the moment before it.
    val moments = moments(case.steps).filter { it.number <= frame.moment }
    val current = moments.lastOrNull() ?: return
    Row(modifier = modifier) {
        MomentList(moments, current, onPick = {})
        Column(modifier = Modifier.weight().fillAll()) {
            Scroll(modifier = Modifier.weight().hExpand(), horizontal = true) {
                Column(modifier = Modifier.fillAll()) {
                    Box(Modifier.weight())
                    Row(modifier = Modifier.hExpand()) {
                        Box(Modifier.weight())
                        Frame(golden, output, live.density, frame, zoom = 1, failed = current.error != null)
                        Box(Modifier.weight())
                    }
                    Box(Modifier.weight())
                }
            }
            Checks(current)
        }
    }
}

@Composable
private fun Player(golden: GoldenController, player: PlayerState, case: CaseResult, modifier: Modifier) {
    val moments = remember(case) { moments(case.steps) }
    SideEffect { player.show(moments.size, moments.firstOrNull { it.error != null }?.number) }
    LaunchedEffect(player.playing) {
        while (player.playing) {
            delay(MOMENT_MS)
            player.advance()
        }
    }
    val current = moments[player.moment.coerceIn(moments.indices)]
    Row(modifier = modifier) {
        MomentList(moments, current) { player.go(it) }
        Column(modifier = Modifier.weight().fillAll()) {
            Stage(golden, player, case, moments, current, Modifier.weight().fillAll())
            Checks(current)
            Timeline(player, moments, current)
        }
    }
}

@Composable
internal fun MomentList(moments: List<Moment>, current: Moment, onPick: (Int) -> Unit) {
    Scroll(
        modifier = with(AtlasTheme) {
            Modifier.width(LIST_WIDTH).vExpand().background(panel, transitionMs = 0).hairline(setOf(BorderSide.Right))
        },
    ) {
        Column(modifier = Modifier.hExpand().align(v = Align.Start)) {
            moments.forEach { moment ->
                key(moment.number) {
                    val chosen = moment === current
                    val row = Modifier.hExpand().pointerCursor().onClick { onPick(moment.number) }
                        .padding(horizontal = 8, vertical = 4)
                    Row(
                        spacing = 8,
                        modifier = (
                            if (chosen) {
                                row.background(AtlasTheme.accent2, transitionMs = 0)
                            } else {
                                row.hoverBackground(AtlasTheme.panel2)
                            }
                            ).testTag("script:step:${moment.number}"),
                    ) {
                        Label(
                            if (moment.error != null) "✕" else "✓",
                            modifier = text(if (moment.error != null) AtlasTheme.failed else AtlasTheme.accent).minWidth(12),
                        )
                        Label(moment.number.toString(), align = 1f, modifier = text(AtlasTheme.dim).minWidth(18))
                        Cap(momentCap(moment))
                        Label(
                            moment.action?.text ?: "початковий стан",
                            align = 0f,
                            maxWidthChars = LIST_CHARS,
                            modifier = text(AtlasTheme.dim).weight(),
                        )
                    }
                }
            }
        }
    }
}

/** Longest action shown in the list before it is cut. */
private const val LIST_CHARS = 18

/** Longest summary and age of a run; both are cut when the bar has little room. */
private const val SUMMARY_CHARS = 28

/** A key as a key cap. */
@Composable
private fun Cap(name: String) {
    Label(
        name,
        modifier = with(AtlasTheme) {
            text(fg).extraBold().border(line2).radius(4).background(panel2, radius = 4, transitionMs = 0)
                .padding(horizontal = 6, vertical = 0).align(v = Align.Center)
        },
    )
}

/** The story at the current moment, or the snapshot taken there. */
@Composable
private fun Stage(
    golden: GoldenController,
    player: PlayerState,
    case: CaseResult,
    moments: List<Moment>,
    current: Moment,
    modifier: Modifier,
) {
    val report = golden.report ?: return
    val snapshots = current.checks.mapNotNull { it.snapshot }
    val snapshot = player.snapshot?.takeIf { it in snapshots }
    val frame = case.frames.firstOrNull { it.moment == current.number }
    Column(modifier = modifier) {
        Row(spacing = 8, modifier = Modifier.hExpand().padding(horizontal = 12, vertical = 8)) {
            Box(Modifier.weight())
            Label(
                "крок ${current.number} з ${moments.size - 1}",
                modifier = text(AtlasTheme.dim).align(v = Align.Center).testTag("script:position"),
            )
            Cap(momentCap(current))
            if (snapshots.isNotEmpty()) {
                Segmented(
                    options = listOf("") + snapshots,
                    selected = snapshot.orEmpty(),
                    title = { if (it.isEmpty()) "кадр" else "▣ $it" },
                    tag = { "script:snapshot:${it.ifEmpty { "frame" }}" },
                    onSelect = { player.snapshot = it.ifEmpty { null } },
                )
            }
            Box(Modifier.weight())
        }
        Scroll(modifier = Modifier.weight().hExpand(), horizontal = true) {
            // The spacers keep the picture in the middle while it is smaller than the stage.
            Column(modifier = Modifier.fillAll()) {
                Box(Modifier.weight())
                Row(modifier = Modifier.hExpand()) {
                    Box(Modifier.weight())
                    when {
                        snapshot != null -> {
                            val shot = report.cases.firstOrNull { it.id == "${case.id}@$snapshot" }
                            if (shot != null) {
                                // A picture that matched was not written out: the golden is the same.
                                val path = if (shot.status == CaseStatus.Same) {
                                    "${report.goldens}/${shot.path}"
                                } else {
                                    "${report.output}/${shot.actualFile}"
                                }
                                Picture(golden, Shot("", path, shot.width, shot.height), player.zoom)
                            }
                        }
                        frame != null ->
                            Frame(golden, report.output, report.density, frame, player.zoom, current.error != null)
                        else -> Note("Для цього кроку немає кадру: перевірте story ще раз.", "script:noframe")
                    }
                    Box(Modifier.weight())
                }
                Box(Modifier.weight())
            }
        }
    }
}

/**
 * The pictures of [frame] at their places, [density] of their pixels to a logical one of the story,
 * with the widget of the moment outlined.
 */
@Composable
internal fun Frame(golden: GoldenController, output: String, density: Int, frame: PlayFrame, zoom: Int, failed: Boolean) {
    val layout = remember(frame) { frameLayout(frame) }
    Box(
        with(AtlasTheme) { Modifier.hairline() }.padding(all = FRAME_MARGIN).align(h = Align.Center, v = Align.Center)
            .testTag("script:frame"),
    ) {
        Stack(Modifier.size(layout.width * zoom, layout.height * zoom).align(h = Align.Start, v = Align.Start)) {
            // The same paths hold other pixels after another run, and a picture reads its file once.
            key(golden.generation, frame) {
                PixelImage(
                    frame.layers.map {
                        PixelLayer(
                            "$output/${it.path}",
                            (it.bounds.x + layout.dx) * density,
                            (it.bounds.y + layout.dy) * density,
                        )
                    },
                    layout.width * density,
                    layout.height * density,
                    modifier = Modifier.align(h = Align.Start, v = Align.Start).testTag("script:picture"),
                    density = density,
                    zoom = zoom,
                )
            }
            frame.target?.let { target ->
                key("target") {
                    Box(
                        place(outlineOf(target), layout, zoom)
                            .border(
                                if (failed) AtlasTheme.failed else AtlasTheme.changed,
                                width = 2,
                                dashed = true,
                            )
                            .testTag("script:target"),
                    )
                }
            }
        }
    }
}

private fun place(bounds: NodeBounds, layout: FrameLayout, zoom: Int): Modifier = Modifier
    .size(bounds.width * zoom, bounds.height * zoom)
    .margins(start = (bounds.x + layout.dx) * zoom, top = (bounds.y + layout.dy) * zoom)
    .align(h = Align.Start, v = Align.Start)

/** What the moment found: each expectation and snapshot, the failure in full. */
@Composable
private fun Checks(moment: Moment) {
    Scroll(
        modifier = with(AtlasTheme) { Modifier.hExpand().height(CHECKS_HEIGHT).hairline(setOf(BorderSide.Top)) },
    ) {
        Column(spacing = 3, modifier = Modifier.hExpand().align(v = Align.Start).padding(horizontal = 12, vertical = 8)) {
            moment.action?.let { Check(it) }
            moment.checks.forEachIndexed { index, step -> key(moment.number, index) { Check(step) } }
            if (moment.action == null && moment.checks.isEmpty()) {
                Note("Стан story до першої дії.", "script:start")
            }
        }
    }
}

@Composable
private fun Check(step: PlayStep) {
    val failed = step.error != null
    Row(spacing = 8, modifier = Modifier.hExpand()) {
        Label(
            when {
                failed -> "✕"
                step.snapshot != null -> "▣"
                else -> "✓"
            },
            modifier = text(if (failed) AtlasTheme.failed else AtlasTheme.accent).minWidth(12),
        )
        Label(
            step.text,
            align = 0f,
            wrap = true,
            maxWidthChars = ERROR_CHARS,
            modifier = text(if (step.action) AtlasTheme.fg else AtlasTheme.dim),
        )
    }
    step.error?.let { Failure(it) }
}

@Composable
private fun Timeline(player: PlayerState, moments: List<Moment>, current: Moment) {
    Row(
        spacing = 4,
        modifier = with(AtlasTheme) {
            Modifier.hExpand().background(panel, transitionMs = 0).hairline(setOf(BorderSide.Top))
                .padding(horizontal = 8, vertical = 6)
        },
    ) {
        ToolButton("", "script:previous", icon = Lucide.SkipBack, enabled = current.number > 0) { player.step(-1) }
        ToolButton(
            "",
            "script:play",
            icon = if (player.playing) Lucide.Pause else Lucide.Play,
            enabled = moments.size > 1,
            active = player.playing,
        ) { player.toggle() }
        ToolButton("", "script:next", icon = Lucide.SkipForward, enabled = current.number < moments.size - 1) {
            player.step(1)
        }
        Scroll(modifier = Modifier.weight(), horizontal = true, vertical = false) {
            Row(spacing = 3, homogeneous = moments.size <= WIDE_TIMELINE, modifier = Modifier.hExpand()) {
                moments.forEach { moment -> key(moment.number) { Tick(player, moment, moment === current) } }
            }
        }
    }
}

/** Up to this many moments the ticks share the width of the timeline equally. */
private const val WIDE_TIMELINE = 14

@Composable
private fun Tick(player: PlayerState, moment: Moment, current: Boolean) {
    val broke = moment.error != null
    Button(
        modifier = with(AtlasTheme) {
            Modifier.hExpand().border(if (current) accent else line2).radius(RADIUS)
                .background(
                    when {
                        broke -> failedFill
                        current -> accent2
                        else -> input
                    },
                    radius = RADIUS,
                    transitionMs = 0,
                )
                .padding(horizontal = 6, vertical = 2).pointerCursor().testTag("script:tick:${moment.number}")
        },
        onClick = { player.go(moment.number) },
    ) {
        Label(
            momentCap(moment),
            modifier = text(
                when {
                    broke -> AtlasTheme.failed
                    current -> AtlasTheme.fg
                    else -> AtlasTheme.dim
                },
            ),
        )
    }
}

/** Behind the tick of a failed moment. */
private val failedFill = Color.hex(0x3A1C20)

@Composable
private fun Failure(message: String) {
    Label(
        message,
        align = 0f,
        wrap = true,
        maxWidthChars = ERROR_CHARS,
        modifier = text(AtlasTheme.failed)
            .background(AtlasTheme.panel2, radius = AtlasTheme.RADIUS, transitionMs = 0)
            .margins(start = 20)
            .padding(horizontal = 8, vertical = 5)
            .align(h = Align.Start)
            .testTag("script:error"),
    )
}

@Composable
private fun Note(message: String, tag: String) {
    Label(
        message,
        align = 0f,
        wrap = true,
        maxWidthChars = ERROR_CHARS,
        modifier = text(AtlasTheme.dim).align(h = Align.Start).testTag(tag),
    )
}

private fun text(color: Color): Modifier =
    with(AtlasTheme) { Modifier.themedText().textColor(color, transitionMs = 0) }
