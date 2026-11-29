// ---------------------------------------------------------------------------
// A run watched while it goes on: after every moment of a script the run writes what the story
// looks like and what was done so far, and a run that is paced then waits for the watcher.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.golden

import dev.knshell.atlas.play.PlayStep
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** The moment written last, in the output directory; its pictures are beside it. */
internal const val LIVE_FILE = "live.json"
internal const val LIVE_DIRECTORY = "live"

/** What the watcher of a paced run asks for, in its output directory. */
internal const val CONTROL_FILE = "control"

/** How many moments keep their pictures, so that a watcher still finds the one it was told about. */
private const val MOMENTS_KEPT = 5
private const val LAYERS_REMOVED = 8
private const val WAIT_POLL_MS = 40L

/** How a live run of a script is paced. */
data class LiveControl(
    val paused: Boolean = false,
    /** Counts the requests to go on by one moment, without waiting. */
    val next: Int = 0,
    /** How long a moment stays while the run is not paused. */
    val delayMs: Long = NORMAL_DELAY_MS,
) {
    fun toText(): String = "paused=$paused\nnext=$next\ndelay=$delayMs\n"

    companion object {
        const val NORMAL_DELAY_MS = 700L

        /** What [text] asks for; what it does not say is as in a new control. */
        fun parse(text: String): LiveControl {
            val values = text.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            val normal = LiveControl()
            return LiveControl(
                paused = values["paused"]?.toBooleanStrictOrNull() ?: normal.paused,
                next = values["next"]?.toIntOrNull() ?: normal.next,
                delayMs = values["delay"]?.toLongOrNull() ?: normal.delayMs,
            )
        }
    }
}

/**
 * One moment of a running script: its case with the steps so far and one frame, and the pixels the
 * frame's pictures have for each logical one. The run's report cannot say that before it has judged
 * its first case, so every moment does.
 */
class LiveMoment(val case: CaseResult, val density: Int)

/**
 * Writes the moments of a run into [output]. With a [control] file it waits after each of them: for
 * the delay the file names, for as long as it says paused, or until it asks for the next one.
 */
internal class LiveWriter(
    private val output: String,
    private val control: String? = null,
    /** The worker of a split run that writes: its moments are named after it. */
    private val shard: Shard? = null,
) {
    private var written = 0L

    /** [density] is the pixels the frame's pictures have for each logical one. */
    suspend fun moment(case: GoldenCase, steps: List<PlayStep>, frame: ShotFrame, density: Int = 1) {
        written++
        val layers = frame.layers.mapIndexed { index, layer ->
            val path = "$LIVE_DIRECTORY/${watchedPrefix(shard)}$written-$index.png"
            writeBytes("$output/$path", layer.picture)
            FrameLayer(path, layer.bounds)
        }
        val old = "$output/$LIVE_DIRECTORY/${watchedPrefix(shard)}${written - MOMENTS_KEPT}"
        repeat(LAYERS_REMOVED) { removeFile("$old-$it.png") }
        // Written as a report of the one case, so that it is read as one; the count tells moments apart.
        val seen = CaseResult(
            id = case.id,
            story = case.story,
            path = case.path,
            status = CaseStatus.Same,
            steps = steps,
            frames = listOf(PlayFrame(frame.moment, layers, frame.target)),
            checkedAt = written,
        )
        val report = GoldenReport(
            goldens = "",
            output = output,
            record = false,
            binary = "",
            environment = RenderEnvironment(listOf(RenderEnvironment.SCALE_KEY to "$density")),
            recorded = null,
            total = 1,
            finished = false,
            cases = listOf(seen),
        )
        writeText("$output/${liveFile(shard)}", report.toJson())
        control?.let { await(it) }
    }

    private suspend fun await(path: String) {
        fun asked() = readText(path)?.let(LiveControl::parse) ?: LiveControl()
        val seen = asked().next
        val since = TimeSource.Monotonic.markNow()
        while (true) {
            val now = asked()
            if (now.next > seen) return
            if (!now.paused && since.elapsedNow() >= now.delayMs.milliseconds) return
            delay(WAIT_POLL_MS)
        }
    }
}

/** The moment a run writing into [output] showed last. */
internal fun readLive(output: String): LiveMoment? {
    val written = readText("$output/$LIVE_FILE")?.let(GoldenReport::parse) ?: return null
    return LiveMoment(written.cases.firstOrNull() ?: return null, written.density)
}
