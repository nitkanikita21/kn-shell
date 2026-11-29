// ---------------------------------------------------------------------------
// A golden run split between worker processes. A run mostly waits for pictures to settle, so several
// of them side by side finish it that much sooner. The process that was asked for the run draws
// nothing: it starts the workers, each under a compositor of its own, and keeps one report of what
// they find, so whoever follows the run sees a run like any other.
//
// The workers share the output directory: the pictures of a case have names of their own, and what
// would collide, the reports and what a watcher is shown, is named after the worker.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.golden

import kotlinx.coroutines.delay

/**
 * The share of worker [index] of [count]: every [count]-th case, beginning at [index]. Stories cost
 * different time, and dealing the cases out one by one spreads them evenly. [owner] is the process
 * that split the run; a worker ends when it does.
 */
data class Shard(val index: Int, val count: Int, val owner: Int) {
    fun <T> of(all: List<T>): List<T> = all.filterIndexed { position, _ -> position % count == index }

    /** Names the files of this worker; no two runs share it, so a worker left behind cannot be mistaken. */
    val name: String get() = "$owner-$index"

    fun toArgument(): String = "$index/$count/$owner"

    companion object {
        fun parse(text: String): Shard? {
            val (index, count, owner) = text.split('/').map { it.toIntOrNull() ?: return null }
                .takeIf { it.size == 3 } ?: return null
            return Shard(index, count, owner).takeIf { index in 0 until count }
        }
    }
}

/** The report of a run, or of its worker [shard], in the output directory. */
internal fun reportFile(shard: Shard?): String = shard?.let { "report.${it.name}.json" } ?: REPORT_FILE

/** The moment a run, or its worker [shard], showed last. */
internal fun liveFile(shard: Shard?): String = shard?.let { "live.${it.name}.json" } ?: LIVE_FILE

/** What the names of the pictures a watcher is shown begin with. */
internal fun watchedPrefix(shard: Shard?): String = shard?.let { "${it.name}-" }.orEmpty()

/** Starting a worker costs about as much as a few cases: fewer than this each is not worth one. */
private const val CASES_PER_WORKER = 8

/** How many workers a run of [cases] cases gets when [wanted] are allowed. */
internal fun workerCount(wanted: Int, cases: Int): Int =
    minOf(wanted, (cases + CASES_PER_WORKER - 1) / CASES_PER_WORKER).coerceAtLeast(1)

/** A started worker. */
internal interface Worker {
    val isRunning: Boolean

    /** Ends it, when the run cannot go on. */
    fun stop()
}

private const val FOLLOW_MS = 200L

/** What a case of a worker that ended without judging it says. */
internal const val LOST_CASE = "the worker that had this case ended before judging it"

/**
 * The run of [options] over [cases], by workers that [start] starts: one report of them all while
 * they go, and at the end what only the whole run can tell, orphans and the record.
 */
internal class GoldenCoordinator(
    private val options: GoldenOptions,
    private val cases: List<GoldenCase>,
    private val binary: String,
    private val owner: Int,
    private val start: (Shard) -> Worker,
    private val log: (String) -> Unit = ::println,
    private val now: () -> Long = ::epochSeconds,
) {
    private val output = options.output
    private val recorded = readRecorded(options.goldens)
    private val order = cases.withIndex().associate { (position, case) -> case.id to position }
    private val shards = workerCount(options.workers, cases.size).let { count -> List(count) { Shard(it, count, owner) } }

    /** The latest report each worker wrote. */
    private val reports = arrayOfNulls<GoldenReport>(shards.size)
    private val logged = mutableSetOf<String>()
    private var environment: RenderEnvironment? = null
    private var latest: LatestShot? = null
    private val latestSeen = arrayOfNulls<String>(shards.size)

    /** The worker whose script a watcher is shown, and what was written for the watcher last. */
    private var followed = 0
    private var moment: String? = null

    suspend fun run(): GoldenReport {
        val started = now()
        clearOutput(output)
        write(emptyList(), message = null, finished = false)
        val workers = mutableListOf<Worker>()
        try {
            shards.forEach { workers += start(it) }
            do {
                delay(FOLLOW_MS)
                // Asked before reading: what a worker wrote before it ended is then read.
                val running = workers.any { it.isRunning }
                val results = follow()
                if (running) {
                    write(results, message(), finished = false)
                    showMoment(results)
                }
            } while (running)
        } finally {
            workers.filter { it.isRunning }.forEach { it.stop() }
        }
        return finish(started)
    }

    /** Reads what the workers have written and returns every result, in the order of the cases. */
    private fun follow(): List<CaseResult> {
        shards.forEachIndexed { index, shard ->
            val report = readText("$output/${reportFile(shard)}")?.let(GoldenReport::parse) ?: return@forEachIndexed
            reports[index] = report
            val picture = report.latest
            if (picture != null && picture.path != latestSeen[index]) {
                latestSeen[index] = picture.path
                latest = picture
            }
        }
        noteEnvironment()
        val results = inOrder(reports.flatMap { it?.cases.orEmpty() })
        results.filter { logged.add(it.id) }.forEach { result ->
            val done = logged.map { it.substringBefore('@') }.distinct().size
            log(
                "golden: [$done/${cases.size}] ${result.status.name.lowercase()} ${result.id}" +
                    (result.error?.let { ": $it" } ?: ""),
            )
        }
        return results
    }

    /** The pictures of a case stay together, the cases as the catalog lists them. */
    private fun inOrder(results: List<CaseResult>): List<CaseResult> =
        results.sortedBy { order[it.id.substringBefore('@')] ?: cases.size }

    private fun noteEnvironment() {
        if (environment != null) return
        environment = reports.firstNotNullOfOrNull { it?.environment } ?: return
        val differences = recorded?.differencesTo(environment!!).orEmpty()
        if (differences.isNotEmpty()) {
            log("golden: the environment differs from the one the goldens were recorded in: ${differences.joinToString()}")
        }
    }

    private fun message(): String? = reports.firstNotNullOfOrNull { it?.message }

    /** Passes on the script of one worker, staying with it for as long as it runs one. */
    private fun showMoment(results: List<CaseResult>) {
        val judged = results.map { it.id.substringBefore('@') }.toSet()
        val running = (listOf(followed) + shards.indices).firstNotNullOfOrNull { index ->
            val text = readText("$output/${liveFile(shards[index])}") ?: return@firstNotNullOfOrNull null
            val case = GoldenReport.parse(text)?.cases?.firstOrNull() ?: return@firstNotNullOfOrNull null
            (index to text).takeIf { case.id !in judged }
        } ?: return
        followed = running.first
        if (running.second != moment) {
            moment = running.second
            writeText("$output/$LIVE_FILE", running.second)
        }
    }

    private fun finish(started: Long): GoldenReport {
        val results = follow().toMutableList()
        var message = message()
        val judged = results.map { it.id.substringBefore('@') }.toSet()
        // A worker that ended its run says itself why cases are missing, if any are.
        val lost = shards.filterIndexed { index, _ -> reports[index]?.finished != true }
            .flatMap { it.of(cases) }
            .filterNot { it.id in judged }
        if (lost.isNotEmpty()) {
            val checkedAt = now()
            lost.forEach {
                log("golden: error ${it.id}: $LOST_CASE")
                results += CaseResult(it.id, it.story, it.path, CaseStatus.Error, error = LOST_CASE, checkedAt = checkedAt)
            }
            message = message ?: "a worker ended before it was done"
        }
        val all = inOrder(results).toMutableList()
        if (options.filter == null) {
            orphans(options.goldens, cases, all).forEach {
                all += it
                log(orphanLine(it))
            }
        }
        if (options.record) {
            val problem = record(options, all, environment, recorded)
            message = message ?: problem
            removeStaged(output)
        }
        message?.let { log("golden: $it") }
        log(summaryLine(options.record, all))
        shards.forEach {
            removeFile("$output/${reportFile(it)}")
            removeFile("$output/${liveFile(it)}")
        }
        latest = null
        val seconds = if (options.filter == null) (now() - started).coerceAtLeast(1) else 0
        return write(all, message, finished = true, seconds = seconds)
    }

    private fun write(results: List<CaseResult>, message: String?, finished: Boolean, seconds: Long = 0): GoldenReport {
        val report = GoldenReport(
            goldens = options.goldens,
            output = output,
            record = options.record,
            binary = binary,
            environment = environment,
            recorded = recorded,
            total = cases.size,
            finished = finished,
            cases = results,
            message = message,
            latest = latest,
            seconds = seconds,
        )
        writeText("$output/$REPORT_FILE", report.toJson())
        return report
    }
}
