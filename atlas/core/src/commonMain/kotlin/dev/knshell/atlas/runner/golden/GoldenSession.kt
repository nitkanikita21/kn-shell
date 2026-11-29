// ---------------------------------------------------------------------------
// One golden run over a list of cases: render, compare with the golden, write the pictures and the
// report; in record mode update the goldens. Rendering is a parameter, so this needs no window.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.golden

import dev.knshell.atlas.play.PlayStep
import dev.knshell.inspect.NodeBounds
import dev.knshell.inspect.comparePng
import dev.knshell.shell.CompositionFailedException
import kotlinx.coroutines.CancellationException

/** The file beside the goldens that says what drew them. */
internal const val ENVIRONMENT_FILE = "environment.txt"

/** The report of the latest run, in the output directory. */
internal const val REPORT_FILE = "report.json"

/** Where the pictures just taken are, in the output directory. */
internal const val LATEST_DIRECTORY = "latest"

/** How many of them stay, so that a watcher still finds the one it was told about. */
private const val LATEST_KEPT = 5

/** Where the frames of the scripts are, in the output directory. */
internal const val FRAMES_DIRECTORY = "steps"

/**
 * Where a record keeps the new pictures until every case has rendered, in the output directory. A run
 * holds none of them in memory: each one that stayed would keep the page of the heap it is in.
 */
internal const val RECORD_DIRECTORY = "record"

/** The pictures one case gave, and why its `play` script failed if it did. */
class CaseShots(
    val base: ByteArray,
    /** Further pictures by suffix: a forced state (`hover`) or a snapshot of the script. */
    val extra: List<Pair<String, ByteArray>> = emptyList(),
    val playFailure: String? = null,
    /** What the script did and expected. */
    val steps: List<PlayStep> = emptyList(),
    /** How the story looked at each moment of the script. */
    val frames: List<ShotFrame> = emptyList(),
)

/** One picture of a frame, placed relative to the story. */
class ShotLayer(val picture: ByteArray, val bounds: NodeBounds)

/** The story at a moment of its script: itself first, then its open popups; see [PlayFrame]. */
class ShotFrame(val moment: Int, val layers: List<ShotLayer>, val target: NodeBounds? = null)

data class GoldenOptions(
    val goldens: String,
    val output: String,
    val record: Boolean = false,
    /** One story or cell, see [goldenCases]; `null` runs everything. */
    val filter: String? = null,
    /** The control file of a run that is watched and paced, see [LiveControl]; `null` goes at once. */
    val live: String? = null,
    /** How many processes may share the run, see [GoldenCoordinator]. */
    val workers: Int = 1,
    /** The `headless-compositor` each worker renders under; needed for more than one. */
    val compositor: String? = null,
    /** Set in a worker: which share of the cases is its own. */
    val shard: Shard? = null,
)

/**
 * Renders [cases] one after another. In a worker they are its share of the run, and what concerns the
 * whole run, the output left by the last one, orphans and the record, is left to the coordinator.
 */
class GoldenSession(
    private val options: GoldenOptions,
    private val cases: List<GoldenCase>,
    private val binary: String,
    /** The pictures of a case; throws when it cannot be rendered. */
    private val capture: suspend (GoldenCase) -> CaseShots,
    /** What draws the pictures; asked once something was captured. */
    private val environment: () -> RenderEnvironment,
    private val log: (String) -> Unit = ::println,
    /** Seconds since the epoch, kept with every result. */
    private val now: () -> Long = ::epochSeconds,
) {
    private val recorded: RenderEnvironment? = readRecorded(options.goldens)
    private var current: RenderEnvironment? = null
    private val results = mutableListOf<CaseResult>()
    private var message: String? = null
    private var latest: LatestShot? = null
    private var shown = 0

    suspend fun run(): GoldenReport {
        val started = now()
        val whole = options.shard == null
        if (whole) clearOutput(options.output)
        write(finished = false)
        for ((index, case) in cases.withIndex()) {
            // The picture of the case itself, for whoever watches the run.
            var picture: ByteArray? = null
            val found = try {
                val shots = capture(case)
                judgeAll(case, shots).also { picture = shots.base }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CompositionFailedException) {
                // Nothing renders after this, so the other cases cannot be judged.
                message = "the composition failed at ${case.id}; ${cases.size - index - 1} case(s) were not run"
                listOf(failed(case, e))
            } catch (e: Throwable) {
                listOf(failed(case, e))
            }
            val checkedAt = now()
            results += found.map { it.copy(checkedAt = checkedAt) }
            picture?.let { show(found.first(), it) }
            found.forEach { result ->
                log("golden: [${index + 1}/${cases.size}] ${result.status.name.lowercase()} ${result.id}" +
                    (result.error?.let { ": $it" } ?: ""))
            }
            if (message != null) break
            write(finished = false)
        }
        if (whole) {
            if (options.filter == null) {
                orphans(options.goldens, cases, results).forEach {
                    results += it
                    log(orphanLine(it))
                }
            }
            if (options.record) {
                val problem = record(options, results, current, recorded)
                message = message ?: problem
                removeStaged(options.output)
            }
            message?.let { log("golden: $it") }
            log(summaryLine(options.record, results))
        }
        latest = null
        // Only a run of the whole catalog says how long one takes.
        val seconds = if (options.filter == null) (now() - started).coerceAtLeast(1) else 0
        return write(finished = true, seconds = seconds)
    }

    /** Puts the picture of [result] where a watcher of the run can see it, if there is one. */
    private fun show(result: CaseResult, picture: ByteArray) {
        shown++
        val named = "$LATEST_DIRECTORY/${watchedPrefix(options.shard)}"
        val path = "$named$shown.png"
        writeBytes("${options.output}/$path", picture)
        removeFile("${options.output}/$named${shown - LATEST_KEPT}.png")
        latest = LatestShot(path, result.id, result.story, result.width, result.height)
    }

    private fun failed(case: GoldenCase, e: Throwable) =
        CaseResult(case.id, case.story, case.path, CaseStatus.Error, error = e.message ?: e::class.simpleName)

    private fun judgeAll(case: GoldenCase, shots: CaseShots): List<CaseResult> {
        val stem = case.path.removeSuffix(".png")
        val first = judge(case.id, case.story, case.path, shots.base)
            .copy(steps = shots.steps, frames = writeFrames(stem, shots.frames))
        val judged = listOf(first) +
            shots.extra.map { (suffix, picture) ->
                judge("${case.id}@$suffix", case.story, "$stem@${safeName(suffix)}.png", picture)
            }
        val failure = shots.playFailure ?: return judged
        return judged +
            CaseResult("${case.id}@play", case.story, "$stem@play.png", CaseStatus.PlayFailed, error = failure)
    }

    /** The frames are only watched, never compared: they go to the output and stay out of goldens. */
    private fun writeFrames(stem: String, frames: List<ShotFrame>): List<PlayFrame> = frames.map { frame ->
        val layers = frame.layers.mapIndexed { index, layer ->
            val path = "$FRAMES_DIRECTORY/$stem/${frame.moment}-$index.png"
            writeBytes("${options.output}/$path", layer.picture)
            FrameLayer(path, layer.bounds)
        }
        PlayFrame(frame.moment, layers, frame.target)
    }

    private fun judge(id: String, story: String, path: String, actual: ByteArray): CaseResult {
        noteEnvironment()
        if (options.record) writeBytes("${options.output}/$RECORD_DIRECTORY/$path", actual)
        val golden = readBytes("${options.goldens}/$path")
        val base = CaseResult(id, story, path, CaseStatus.New)
        if (golden == null) {
            // Compared with itself only to learn its size (and that it is a readable picture).
            val size = comparePng(actual, actual)
            writeBytes("${options.output}/${base.actualFile}", actual)
            return base.copy(width = size.actualWidth, height = size.actualHeight)
        }
        val difference = comparePng(golden, actual)
        val compared = base.copy(
            status = if (difference.isEqual) CaseStatus.Same else CaseStatus.Changed,
            differingPixels = difference.differingPixels,
            width = difference.actualWidth,
            height = difference.actualHeight,
            expectedWidth = difference.expectedWidth,
            expectedHeight = difference.expectedHeight,
        )
        difference.diff?.let { diff ->
            writeBytes("${options.output}/${compared.expectedFile}", golden)
            writeBytes("${options.output}/${compared.actualFile}", actual)
            writeBytes("${options.output}/${compared.diffFile}", diff)
        }
        return compared
    }

    /** Learns the environment at the first picture, and says at once when the goldens had another. */
    private fun noteEnvironment() {
        if (current != null) return
        val now = environment()
        current = now
        val differences = recorded?.differencesTo(now).orEmpty()
        if (differences.isNotEmpty()) {
            log("golden: the environment differs from the one the goldens were recorded in: ${differences.joinToString()}")
        }
    }

    private fun write(finished: Boolean, seconds: Long = 0): GoldenReport {
        val report = GoldenReport(
            goldens = options.goldens,
            output = options.output,
            record = options.record,
            binary = binary,
            environment = current,
            recorded = recorded,
            total = cases.size,
            finished = finished,
            cases = results.toList(),
            message = message,
            latest = latest,
            seconds = seconds,
        )
        writeText("${options.output}/${reportFile(options.shard)}", report.toJson())
        return report
    }
}

/**
 * The exit status of a finished run: 0 when it did what was asked. A check passes only when every
 * case matches its golden and no golden is left over; a record only when it wrote the goldens.
 */
fun exitCode(report: GoldenReport): Int {
    val passed = report.finished && report.message == null &&
        if (report.record) {
            report.count(CaseStatus.Error) == 0 && report.count(CaseStatus.PlayFailed) == 0
        } else {
            report.cases.all { it.status == CaseStatus.Same }
        }
    return if (passed) 0 else 1
}

/** What drew the goldens of [directory]; `null` when none were recorded. */
internal fun readRecorded(directory: String): RenderEnvironment? =
    readText("$directory/$ENVIRONMENT_FILE")?.let(RenderEnvironment::parse)

/** The goldens no case of a run of everything produces, given what the run found. */
internal fun orphans(goldens: String, cases: List<GoldenCase>, results: List<CaseResult>): List<CaseResult> {
    // The pictures a case did not get to take, because it failed or never ran, are missing and
    // not orphaned.
    val judged = results.map { it.path }.toSet()
    val failed = results.filter { it.status == CaseStatus.Error || it.status == CaseStatus.PlayFailed }
    val unfinished = (failed.map { it.path } + cases.map { it.path }.filterNot { it in judged })
        .map(::stemOf).toSet()
    val sets = cases.mapNotNull { it.set?.name }.map(::safeName).toSet()
    return listFiles(goldens, ".png")
        .filterNot { it in judged || stemOf(it) in unfinished }
        .map { path ->
            val names = stemOf(path).split('/')
            val story = names.drop(if (names.first() in sets) 1 else 0).take(2).joinToString("/")
            CaseResult(path.removeSuffix(".png"), story, path, CaseStatus.Orphan)
        }
}

internal fun orphanLine(orphan: CaseResult): String =
    "golden: orphan ${orphan.path}: no story produces it (delete it if the story is gone)"

/** The path of a case's pictures without the extension and the state or snapshot suffix. */
private fun stemOf(path: String): String = path.removeSuffix(".png").substringBefore('@')

/**
 * Makes the new pictures of a record the goldens, all or nothing: a golden set is only rewritten when
 * every case rendered. [current] drew the run, [recorded] the goldens there were.
 *
 * @return why nothing was written, when nothing was.
 */
internal fun record(
    options: GoldenOptions,
    results: List<CaseResult>,
    current: RenderEnvironment?,
    recorded: RenderEnvironment?,
): String? {
    if (results.any { it.status == CaseStatus.Error || it.status == CaseStatus.PlayFailed }) {
        return "nothing was written: some cases failed"
    }
    if (current != null && recorded != null && current != recorded && options.filter != null) {
        return "nothing was written: the environment differs from the recorded one, record without a story filter"
    }
    results.filter { it.status == CaseStatus.New || it.status == CaseStatus.Changed }.forEach { result ->
        val staged = "${options.output}/$RECORD_DIRECTORY/${result.path}"
        val picture = checkNotNull(readBytes(staged)) { "the new picture of ${result.id} is gone: $staged" }
        writeBytes("${options.goldens}/${result.path}", picture)
    }
    if (current != null && current != recorded) {
        writeText("${options.goldens}/$ENVIRONMENT_FILE", current.toText())
    }
    return null
}

/** Removes what a record kept until it was over. */
internal fun removeStaged(output: String) {
    listFiles("$output/$RECORD_DIRECTORY", ".png").forEach { removeFile("$output/$RECORD_DIRECTORY/$it") }
}

internal fun summaryLine(record: Boolean, results: List<CaseResult>): String {
    val counts = CaseStatus.entries
        .map { status -> status to results.count { it.status == status } }
        .filter { it.second > 0 }
        .joinToString { (status, count) -> "$count ${status.name.lowercase()}" }
    return "golden: ${if (record) "record" else "check"}: ${counts.ifEmpty { "no cases" }}"
}

/** Removes the pictures a previous run left, so that none of them passes for a result of this one. */
internal fun clearOutput(output: String) {
    removeFile("$output/$REPORT_FILE")
    removeFile("$output/$LIVE_FILE")
    // Reports of workers whose run was cut short.
    listFiles(output, ".json")
        .filter { '/' !in it && (it.startsWith("report.") || it.startsWith("live.")) }
        .forEach { removeFile("$output/$it") }
    listFiles(output, ".png")
        .filter {
            it.endsWith(".expected.png") || it.endsWith(".actual.png") || it.endsWith(".diff.png") ||
                it.startsWith("$FRAMES_DIRECTORY/") || it.startsWith("$LATEST_DIRECTORY/") ||
                it.startsWith("$LIVE_DIRECTORY/") || it.startsWith("$RECORD_DIRECTORY/")
        }
        .forEach { removeFile("$output/$it") }
}
