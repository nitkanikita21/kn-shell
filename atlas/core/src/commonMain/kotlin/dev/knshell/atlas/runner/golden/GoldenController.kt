// ---------------------------------------------------------------------------
// The golden check as the atlas window sees it. The window never takes the pictures itself: it draws
// on another renderer. It starts the same run Gradle does, as a process of its own, and reads the
// report that run writes.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)

package dev.knshell.atlas.runner.golden

import kotlin.time.TimeSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.knshell.compose.launchOnUiThread
import dev.knshell.process.ChildProcess
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toKString
import kotlinx.coroutines.delay
import platform.posix.getpid
import platform.posix.readlink

private const val POLL_MS = 200L

/** Below the output directory: where a check of a few stories puts its pictures first. */
private const val PARTIAL = "partial"
private const val PATH_BYTES = 4096

/** How the differing pictures of a case are shown. */
enum class DiffMode(val title: String) {
    Side("Поруч"),
    Diff("Різниця"),
    Flip("Перемикати"),
}

/** The worst status of every story that has something to show; stories that match are left out. */
fun storyStatuses(report: GoldenReport): Map<String, CaseStatus> {
    val worst = listOf(CaseStatus.Error, CaseStatus.PlayFailed, CaseStatus.Changed, CaseStatus.New, CaseStatus.Orphan)
    return report.cases.filter { it.status != CaseStatus.Same }
        .groupBy { it.story }
        .mapValues { (_, cases) -> worst.first { status -> cases.any { it.status == status } } }
}

private val STATUS_NAMES = listOf(
    CaseStatus.Changed to "змінено",
    CaseStatus.New to "нових",
    CaseStatus.Error to "з помилкою",
    CaseStatus.PlayFailed to "сценаріїв упало",
    CaseStatus.Orphan to "зайвих",
)

/** What differs after a run, one line per kind: `змінено: 2`. Empty when everything matches. */
fun differences(report: GoldenReport): List<Pair<CaseStatus, String>> = STATUS_NAMES
    .filter { report.count(it.first) > 0 }
    .map { (status, name) -> status to "$name: ${report.count(status)}" }

/** The case a result belongs to: its id without the state or snapshot. */
private fun CaseResult.caseId(): String = id.substringBefore('@')

/**
 * [previous] with what a check of a part of the catalog, [partial], found: results of the stories it
 * checked are replaced, the rest is kept. With [byCase] only the results of the cases it got to are,
 * as after a check that was stopped in the middle of a story. Results of an earlier build stay on
 * show as stale ones.
 */
internal fun mergeReports(
    previous: GoldenReport?,
    partial: GoldenReport,
    goldens: String,
    output: String,
    byCase: Boolean = false,
): GoldenReport {
    val fresh = partial.copy(goldens = goldens, output = output, latest = null)
    val old = previous?.takeIf { it.goldens == goldens && !it.record } ?: return fresh
    fun part(case: CaseResult) = if (byCase) case.caseId() else case.story
    val replaced = partial.cases.map(::part).toSet()
    val outdated = old.binary != partial.binary
    // A check of a part does not look for orphans, so the known ones remain.
    val kept = old.cases.filter { part(it) !in replaced || it.status == CaseStatus.Orphan }
        .map { if (outdated) it.copy(stale = true) else it }
    val cases = kept + partial.cases
    return fresh.copy(cases = cases, total = cases.size, seconds = old.seconds)
}

/** Where a running check is. */
class CheckProgress(
    val done: Int,
    val total: Int,
    /** How much longer it takes at the pace so far; `null` until there is a pace. */
    val secondsLeft: Long?,
    /** What differs so far, one line per kind. */
    val found: List<Pair<CaseStatus, String>>,
    /** The picture taken last, with its path made whole. */
    val latest: LatestShot?,
    /** The cases that differ so far; their pictures are in [output]. */
    val differing: List<CaseResult> = emptyList(),
    val output: String = "",
    /** The pixels those pictures have for each logical one. */
    val density: Int = 1,
    /** The script running right now, its frame's pictures in [output]; `null` between scripts. */
    val moment: LiveMoment? = null,
)

/** The paced run of one script, while there is one: whose and which [case] it is, and its pace. */
data class LiveRun(val story: String, val case: String, val control: LiveControl)

/** How the message of a report of a stopped check begins. */
internal const val STOPPED = "зупинено"

/** Cases to see before the pace says anything about the rest. */
private const val PACE_AFTER = 3

/** One line that says how a run went. */
fun summaryText(report: GoldenReport): String {
    if (!report.finished) return "${report.cases.size}/${report.total}"
    return differences(report).joinToString(" · ") { it.second }
        .ifEmpty { "без змін: ${report.count(CaseStatus.Same)}" }
}

class GoldenController(
    /** Read again for every check: a Gradle run may have rewritten it. `null` when there is none. */
    private val config: () -> GoldenConfig?,
    /** [fileStamp] of the executable showing the window. */
    val binaryStamp: String,
    /** A path that starts that same executable. */
    private val ownBinary: String,
) {
    val available: Boolean = config() != null

    var report by mutableStateOf<GoldenReport?>(null)
        private set
    var running by mutableStateOf(false)
        private set

    /** What went wrong with the last action. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** Grows whenever the pictures on disk may have changed. */
    var generation by mutableStateOf(0)
        private set
    var onlyChanged by mutableStateOf(false)
    var mode by mutableStateOf(DiffMode.Side)

    init {
        // The result of an earlier check is still worth showing; `blocker` says when it is stale.
        config()?.let { report = stored(it) }
    }

    /** How far the running check is, as `12/37`. */
    var progress by mutableStateOf<String?>(null)
        private set

    /** The running check in detail; `null` when there is none or it has not reported yet. */
    var current by mutableStateOf<CheckProgress?>(null)
        private set

    /** The paced run of a script, if that is what runs. */
    var live by mutableStateOf<LiveRun?>(null)
        private set

    private var controlPath: String? = null

    /** Stops the paced run where it is, or lets it go on. */
    fun pause() = steer { it.copy(paused = !it.paused) }

    /** Goes on by one moment without waiting, also when paused. */
    fun next() = steer { it.copy(next = it.next + 1) }

    /** How long a moment of the paced run stays. */
    fun pace(delayMs: Long) = steer { it.copy(delayMs = delayMs) }

    private fun steer(change: (LiveControl) -> LiveControl) {
        val run = live ?: return
        val path = controlPath ?: return
        val control = change(run.control)
        try {
            writeText(path, control.toText())
            live = run.copy(control = control)
        } catch (e: IllegalStateException) {
            problem = e.message
        }
    }

    private var process: ChildProcess? = null
    private var stopRequested = false

    /** Ends the running check. What it has already checked joins the report. */
    fun stop() {
        val child = process ?: return
        if (!child.isRunning) return
        stopRequested = true
        child.stop()
    }

    /** What the latest check was asked for; `null` for the whole catalog. */
    var lastFilter by mutableStateOf<String?>(null)
        private set

    /**
     * Starts a check in a process of its own and follows its report. With [filter], a group or a
     * story, only that is checked and its results join the ones already there.
     */
    fun check(filter: String? = null) = start(filter, paced = null)

    /** Checks the case [case] of [story] with its script paced, so that it can be watched. */
    fun runLive(story: String, case: String) = start(case, paced = story)

    private fun start(filter: String?, paced: String?) {
        val config = config() ?: return
        if (running) return
        config.fontsProblem?.let {
            // Pictures in other fonts would all differ from the goldens.
            problem = "перевірка неможлива: $it"
            return
        }
        running = true
        stopRequested = false
        lastFilter = filter
        progress = null
        current = null
        problem = null
        // What is on disk, which a Gradle run may have written since this window read it.
        val previous = stored(config) ?: report
        // The whole catalog replaces the report; a part keeps it on show until it is done.
        if (filter == null) report = null
        // Beside the results already there, which a check that is stopped goes on showing.
        val output = "${config.output}/$PARTIAL"
        launchOnUiThread {
            try {
                removeFile("$output/$REPORT_FILE")
                removeFile("$output/$LIVE_FILE")
                val control = paced?.let { "$output/$CONTROL_FILE" }
                if (paced != null && control != null) {
                    controlPath = control
                    writeText(control, LiveControl().toText())
                    live = LiveRun(paced, filter ?: paced, LiveControl())
                }
                val started = TimeSource.Monotonic.markNow()
                val command = config.command(ownBinary, output, filter, control)
                val child = ChildProcess.start(command, config.environment)
                process = child
                try {
                    var seen: GoldenReport? = null
                    while (child.isRunning) {
                        delay(POLL_MS)
                        val moment = readLive(output)
                        read(output)?.let {
                            seen = it
                            follow(it, filter, started.elapsedNow().inWholeSeconds, moment)
                        }
                    }
                    val done = read(output)
                    report = when {
                        done?.finished == true && filter == null -> replace(done, config, output)
                        // A paced run is of one case: the other cells of its story stay.
                        done?.finished == true -> keep(
                            mergeReports(previous, done, config.goldens, config.output, byCase = paced != null),
                            done,
                            output,
                        )
                        // The kill may have cut the file short: then the last report read counts.
                        stopRequested -> stopped(previous, done ?: seen, config, output)
                        else -> {
                            problem = "прогін не завершився (код ${child.exitStatus}), деталі у виводі атласу"
                            report ?: previous
                        }
                    }
                } finally {
                    process = null
                    child.close()
                }
            } catch (e: Exception) {
                problem = e.message
                report = report ?: previous
            } finally {
                running = false
                progress = null
                current = null
                live = null
                controlPath = null
                generation++
            }
        }
    }

    private fun follow(latest: GoldenReport, filter: String?, elapsed: Long, moment: LiveMoment?) {
        val judged = latest.cases.map { it.caseId() }.toSet()
        val done = judged.size
        progress = "$done/${latest.total}"
        current = CheckProgress(
            done = done,
            total = latest.total,
            secondsLeft = if (done >= PACE_AFTER) elapsed * (latest.total - done) / done else null,
            found = differences(latest),
            latest = latest.latest?.let { it.copy(path = "${latest.output}/${it.path}") },
            differing = latest.cases.filter { it.status != CaseStatus.Same },
            output = latest.output,
            density = latest.density,
            // Once its case is judged, a moment is history.
            moment = moment?.takeIf { it.case.id !in judged },
        )
        if (filter == null) report = latest
    }

    /** The report of a finished check of everything, moved to where the results are kept. */
    private fun replace(done: GoldenReport, config: GoldenConfig, from: String): GoldenReport {
        // Pictures of the run before would be taken for ones of this one.
        listFiles(config.output, ".png")
            .filterNot { it.startsWith("$PARTIAL/") }
            .forEach { removeFile("${config.output}/$it") }
        return keep(done.copy(goldens = config.goldens, output = config.output, latest = null), done, from)
    }

    /** [previous] with the cases the stopped check got to, or as it was when it got to none. */
    private fun stopped(previous: GoldenReport?, partial: GoldenReport?, config: GoldenConfig, from: String): GoldenReport? {
        if (partial == null || partial.cases.isEmpty()) return previous
        val done = partial.cases.map { it.caseId() }.distinct().size
        val merged = mergeReports(previous, partial, config.goldens, config.output, byCase = true)
            .copy(finished = true, message = "$STOPPED: перевірено $done з ${partial.total}")
        return keep(merged, partial, from)
    }

    /** Moves the pictures of [partial] out of [from] to the others and writes [merged] there. */
    private fun keep(merged: GoldenReport, partial: GoldenReport, from: String): GoldenReport {
        partial.cases.forEach { case ->
            // A case that matched wrote no pictures of its own, but its script has frames.
            val differing = if (case.status == CaseStatus.Same) {
                emptyList()
            } else {
                listOf(case.expectedFile, case.actualFile, case.diffFile)
            }
            (differing + case.frames.flatMap { frame -> frame.layers.map { it.path } }).forEach { file ->
                readBytes("$from/$file")?.let { writeBytes("${merged.output}/$file", it) }
            }
        }
        writeText("${merged.output}/$REPORT_FILE", merged.toJson())
        return merged
    }

    /** Why [scope] cannot be accepted now, or `null` when it can. */
    fun blocker(scope: AcceptScope): String? = when {
        running -> "перевірка ще триває"
        else -> report?.acceptBlocker(scope, binaryStamp) ?: if (report == null) "ще нічого не перевірено" else null
    }

    /** Makes the new pictures of [scope] the goldens. */
    fun take(scope: AcceptScope) {
        val current = report ?: return
        if (running) return
        try {
            report = accept(current, scope, binaryStamp)
            problem = null
        } catch (e: Exception) {
            problem = e.message
        }
        generation++
    }

    /** The finished report of an earlier check of these goldens, if there is one. */
    private fun stored(config: GoldenConfig): GoldenReport? =
        read(config.output)?.takeIf { !it.record && it.finished && it.goldens == config.goldens }

    private fun read(output: String): GoldenReport? =
        readText("$output/$REPORT_FILE")?.let(GoldenReport::parse)

    companion object {
        /** The controller of the running atlas, configured by the file beside its executable. */
        fun forThisProcess(): GoldenController {
            val directory = executablePath()?.substringBeforeLast('/')
            return GoldenController(
                config = {
                    directory?.let { readText("$it/${GoldenConfig.FILE_NAME}") }?.let(GoldenConfig::parse)
                },
                binaryStamp = fileStamp("/proc/self/exe").orEmpty(),
                // Still this build when the file on disk is replaced while the window is open.
                ownBinary = "/proc/${getpid()}/exe",
            )
        }

        internal fun executablePath(): String? = memScoped {
            val buffer = allocArray<ByteVar>(PATH_BYTES)
            val length = readlink("/proc/self/exe", buffer, (PATH_BYTES - 1).convert()).toInt()
            if (length <= 0) return@memScoped null
            buffer.toKString().take(length).removeSuffix(" (deleted)")
        }
    }
}
