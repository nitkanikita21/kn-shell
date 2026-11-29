package dev.knshell.atlas.runner.golden

import dev.knshell.atlas.core.GoldenSet
import dev.knshell.atlas.core.arg.ArgSnapshot
import dev.knshell.atlas.runner.parseGoldenOptions
import dev.knshell.atlas.sampleGroup
import dev.knshell.inspect.NodeBounds
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OWNER = 4321

class GoldenWorkersTest {

    /** Enough cases for three workers: the sample group in several environments. */
    private val sets = listOf("A", "B", "C", "D", "E").map { GoldenSet(it, ArgSnapshot(emptyMap())) }
    private val work = Workspace()
    private val cases = goldenCases(listOf(sampleGroup()), sets = sets)
    private val asked = mutableListOf<Shard>()

    private class Ended : Worker {
        override val isRunning = false

        override fun stop() = Unit
    }

    /**
     * A split run whose workers are sessions that run to their end as they are started. A worker in
     * [dies] ends without writing anything.
     */
    private fun split(
        workers: Int = 3,
        record: Boolean = false,
        filter: String? = null,
        dies: Set<Int> = emptySet(),
        over: List<GoldenCase> = cases,
        capture: (GoldenCase) -> ByteArray = { redPng },
    ): GoldenReport = runBlocking {
        val options = GoldenOptions(work.goldens, work.output, record, filter, workers = workers)
        GoldenCoordinator(
            options = options,
            cases = over,
            binary = "build-1",
            owner = OWNER,
            start = { shard ->
                asked += shard
                if (shard.index !in dies) {
                    runBlocking {
                        GoldenSession(
                            options = options.copy(shard = shard),
                            cases = shard.of(over),
                            binary = "build-1",
                            capture = { CaseShots(capture(it)) },
                            environment = { sampleEnvironment },
                            log = {},
                        ).run()
                    }
                }
                Ended()
            },
            log = { work.log += it },
        ).run()
    }

    @Test
    fun `every case is in the share of exactly one worker`() {
        val shares = List(3) { Shard(it, 3, OWNER).of(cases) }

        assertEquals(cases.map { it.id }.sorted(), shares.flatten().map { it.id }.sorted())
        assertTrue(shares.maxOf { it.size } - shares.minOf { it.size } <= 1)
    }

    @Test
    fun `a share is told to a worker and read back`() {
        val shard = Shard(2, 4, OWNER)

        assertEquals(shard, Shard.parse(shard.toArgument()))
        assertNull(Shard.parse("4/4/1"))
        assertNull(Shard.parse("1/2"))
        val options = parseGoldenOptions(arrayOf("--golden=g", "--workers=4", "--compositor=/c", "--shard=1/4/9"))!!
        assertEquals(Triple(4, "/c", Shard(1, 4, 9)), Triple(options.workers, options.compositor, options.shard))
    }

    @Test
    fun `few cases get few workers`() {
        assertEquals(1, workerCount(wanted = 4, cases = 1))
        assertEquals(1, workerCount(wanted = 4, cases = 8))
        assertEquals(2, workerCount(wanted = 4, cases = 9))
        assertEquals(4, workerCount(wanted = 4, cases = 804))
        assertEquals(1, workerCount(wanted = 4, cases = 0))
    }

    @Test
    fun `the report of a split run is that of one run`() {
        split(record = true)
        val red = cases[7]

        val report = split { if (it.id == red.id) bluePng else redPng }

        assertEquals(3, asked.takeLast(3).map { it.index }.distinct().size)
        assertEquals(cases.map { it.id }, report.cases.map { it.id })
        assertEquals(cases.size, report.total)
        assertEquals(listOf(red.id), report.cases.filter { it.status == CaseStatus.Changed }.map { it.id })
        assertTrue(report.finished)
        assertEquals(sampleEnvironment, report.environment)
        assertNotNull(readBytes("${work.output}/${report.cases[7].diffFile}"))
        assertEquals(report.cases.map { it.id }, GoldenReport.parse(readText("${work.output}/report.json")!!)!!.cases.map { it.id })
        // What the workers wrote for the coordinator is gone.
        assertEquals(emptyList(), listFiles(work.output, ".json").filter { it.startsWith("report.$OWNER") })
        assertEquals(1, work.log.count { it.startsWith("golden: [") && red.id in it && "changed" in it })
    }

    @Test
    fun `a split record writes every golden once all have rendered`() {
        val report = split(record = true)

        assertEquals(0, exitCode(report))
        assertTrue(cases.all { work.golden(it) != null })
        assertEquals(sampleEnvironment.toText(), readText("${work.goldens}/environment.txt"))
        assertEquals(emptyList(), listFiles("${work.output}/record", ".png"))
    }

    @Test
    fun `one failing case in any worker keeps a split record from writing`() {
        val report = split(record = true) { if (it.id == cases[4].id) error("boom") else redPng }

        assertEquals(1, report.count(CaseStatus.Error))
        assertTrue("nothing was written" in report.message.orEmpty())
        assertTrue(cases.none { work.golden(it) != null })
        assertEquals(emptyList(), listFiles("${work.output}/record", ".png"))
    }

    @Test
    fun `the cases of a worker that died are errors and nothing is recorded`() {
        val report = split(record = true, dies = setOf(1))

        val lost = Shard(1, 3, OWNER).of(cases).map { it.id }
        assertEquals(lost, report.cases.filter { it.status == CaseStatus.Error }.map { it.id })
        assertEquals(cases.size, report.cases.size)
        assertTrue(report.finished)
        assertTrue(cases.none { work.golden(it) != null })
        assertEquals(1, exitCode(report))
    }

    @Test
    fun `orphans are told from the cases of all the workers`() {
        split(record = true)
        writeBytes("${work.goldens}/A/Button/Gone.png", redPng)

        val report = split()

        assertEquals(listOf("A/Button/Gone.png"), report.cases.filter { it.status != CaseStatus.Same }.map { it.path })
        assertEquals(CaseStatus.Orphan, report.cases.last().status)
    }

    @Test
    fun `the output of an earlier split run does not outlive it`() {
        writeText("${work.output}/report.999-0.json", "{}")
        writeText("${work.output}/live.999-0.json", "{}")

        split()

        assertNull(readText("${work.output}/report.999-0.json"))
        assertNull(readText("${work.output}/live.999-0.json"))
    }

    @Test
    fun `the script a worker runs reaches the watcher of the whole run`(): Unit = runBlocking {
        val case = cases[1]
        GoldenCoordinator(
            options = GoldenOptions(work.goldens, work.output, workers = 3),
            cases = cases,
            binary = "build-1",
            owner = OWNER,
            start = { shard ->
                if (shard.index == 1) {
                    val frame = ShotFrame(0, listOf(ShotLayer(redPng, NodeBounds(0, 0, 2, 2))))
                    runBlocking { LiveWriter(work.output, shard = shard).moment(case, emptyList(), frame) }
                }
                // Runs for the first two times it is asked.
                object : Worker {
                    private var asked = 0
                    override val isRunning get() = asked++ < 2

                    override fun stop() = Unit
                }
            },
            log = {},
        ).run()

        val moment = readLive(work.output)!!
        assertEquals(case.id, moment.case.id)
        val picture = moment.case.frames.single().layers.single().path
        assertTrue(picture.startsWith("live/$OWNER-1-"), picture)
        assertNotNull(readBytes("${work.output}/$picture"))
    }

    @Test
    fun `a run is split only when it is not watched moment by moment`() {
        val config = GoldenConfig("/c", "/g", "/o", emptyMap(), workers = 4)

        val shared = config.command("/atlas", filter = "Button")
        assertEquals("/atlas", shared.first())
        val options = parseGoldenOptions(shared.drop(1).toTypedArray())!!
        assertEquals(4 to "/c", options.workers to options.compositor)
        assertEquals("Button", options.filter)

        assertEquals(listOf("/c", "--", "/atlas"), config.command("/atlas", live = "/control").take(3))
        assertEquals(listOf("/c", "--", "/atlas"), config.copy(workers = 1).command("/atlas").take(3))
    }
}
