package dev.knshell.atlas.runner.golden

import dev.knshell.atlas.play.PlayStep
import dev.knshell.inspect.NodeBounds
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.atlas.core.GoldenSet
import dev.knshell.atlas.dsl.controls
import dev.knshell.inspect.InteractionState
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Cases per golden set, and what states and play scripts add to a run. */
class GoldenStoryTest {

    private val sets = controls {
        golden("Dark")
        golden("Light")
        wrap { _, story -> story() }
    }.sets

    private val catalog = listOf(
        group("Menu", category = "Overlays") {
            docs("""
                A menu.
            """)
            render { _ -> }
            story("Basic", states = listOf(InteractionState.Hover), play = Play { })
        },
    )

    @Test
    fun `a group keeps its category docs states and script`() {
        val group = catalog.single()

        assertEquals("Overlays", group.category)
        assertEquals("A menu.", group.docs)
        assertEquals(listOf(InteractionState.Hover), group.entries.single().states)
        assertEquals("target", group.entries.single().stateTarget)
        assertNotNull(group.entries.single().play)
    }

    @Test
    fun `every golden set gives its own cases and files`() {
        val cases = goldenCases(catalog, sets = sets)

        assertEquals(listOf("Dark/Menu/Basic", "Light/Menu/Basic"), cases.map { it.id })
        assertEquals(listOf("Dark/Menu/Basic.png", "Light/Menu/Basic.png"), cases.map { it.path })
        assertEquals(listOf("Menu/Basic", "Menu/Basic"), cases.map { it.story })
        assertEquals(2, goldenCases(catalog, "menu/basic", sets).size)
        assertEquals(listOf("Light/Menu/Basic"), goldenCases(catalog, "light/menu/basic", sets).map { it.id })
    }

    @Test
    fun `states and snapshots are pictures of their own`() {
        val work = Workspace()
        val shots = CaseShots(redPng, listOf("hover" to bluePng, "open" to redPng))

        assertEquals(0, exitCode(work.session(record = true) { shots }))
        val report = work.session { shots }

        assertEquals(
            listOf("Menu/Basic", "Menu/Basic@hover", "Menu/Basic@open"),
            report.cases.map { it.id },
        )
        assertEquals(3, report.count(CaseStatus.Same))
        assertContentEquals(bluePng, readBytes("${work.goldens}/Menu/Basic@hover.png"))
    }

    @Test
    fun `a failed script fails the run and leaves the goldens alone`() {
        val work = Workspace()
        work.session(record = true) { CaseShots(redPng, listOf("open" to redPng)) }
        val broken = CaseShots(bluePng, playFailure = "after step 1: no menu")

        val check = work.session { broken }
        val record = work.session(record = true) { broken }

        val failure = check.cases.single { it.status == CaseStatus.PlayFailed }
        assertEquals("Menu/Basic@play" to "after step 1: no menu", failure.id to failure.error)
        // The snapshot the script did not reach is missing, not left over.
        assertEquals(0, check.count(CaseStatus.Orphan))
        assertEquals(1, exitCode(check))
        assertEquals(1, exitCode(record))
        assertContentEquals(redPng, readBytes("${work.goldens}/Menu/Basic.png"))
        assertNull(readBytes("${work.goldens}/Menu/Basic@play.png"))
    }

    @Test
    fun `a golden no state or snapshot produces any more is an orphan of its story`() {
        val work = Workspace()
        work.session(record = true, sets = sets) { CaseShots(redPng, listOf("hover" to redPng)) }

        val report = work.session(sets = sets) { CaseShots(redPng) }

        val orphans = report.cases.filter { it.status == CaseStatus.Orphan }
        assertEquals(listOf("Menu/Basic", "Menu/Basic"), orphans.map { it.story })
        assertEquals(setOf("Dark/Menu/Basic@hover", "Light/Menu/Basic@hover"), orphans.map { it.id }.toSet())
    }

    private fun Workspace.session(
        record: Boolean = false,
        sets: List<GoldenSet> = emptyList(),
        capture: (GoldenCase) -> CaseShots,
    ): GoldenReport = runSession(goldenCases(catalog, sets = sets), record, capture)

    @Test
    fun `frames go to the output beside the report and never to the goldens`() {
        val workspace = Workspace()
        val case = workspace.cases.first()
        val frame = ShotFrame(
            1,
            listOf(
                ShotLayer(redPng, NodeBounds(0, 0, 2, 2)),
                ShotLayer(bluePng, NodeBounds(-3, 4, 2, 2)),
            ),
            target = NodeBounds(1, 1, 1, 1),
        )
        fun run(frames: List<ShotFrame>) = workspace.runSession(listOf(case), record = true) {
            CaseShots(redPng, steps = listOf(PlayStep("press Enter", action = true, target = "a")), frames = frames)
        }

        val report = run(listOf(frame))

        val kept = report.cases.single().frames.single()
        assertEquals(listOf("steps/${case.path.removeSuffix(".png")}/1-0.png", "steps/${case.path.removeSuffix(".png")}/1-1.png"), kept.layers.map { it.path })
        assertContentEquals(bluePng, readBytes("${workspace.output}/${kept.layers[1].path}"))
        assertEquals(listOf(case.path, ENVIRONMENT_FILE).sorted(), listFiles(workspace.goldens, "").sorted())
        val read = GoldenReport.parse(readText("${workspace.output}/$REPORT_FILE")!!)!!
        assertEquals(report.cases, read.cases)

        // The next run starts without the frames of this one.
        run(emptyList())
        assertNull(readBytes("${workspace.output}/${kept.layers[0].path}"))
    }
}
