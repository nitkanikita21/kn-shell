package dev.knshell.atlas.runner.golden

import dev.knshell.atlas.play.PlayStep
import dev.knshell.atlas.runner.AtlasHostService
import dev.knshell.atlas.runner.parseGoldenOptions
import dev.knshell.atlas.sampleGroup
import dev.knshell.inspect.NodeBounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class LiveTest {

    private val work = Workspace()
    private val case = work.cases.first()
    private val frame = ShotFrame(1, listOf(ShotLayer(redPng, NodeBounds(0, 0, 2, 2))))
    private val steps = listOf(PlayStep("click a", action = true))
    private val control = "${work.output}/control"

    @Test
    fun `a control survives its file and what it leaves out is as new`() {
        val asked = LiveControl(paused = true, next = 3, delayMs = 350)

        assertEquals(asked, LiveControl.parse(asked.toText()))
        assertEquals(LiveControl(), LiveControl.parse(""))
        assertEquals(LiveControl(next = 2), LiveControl.parse("next=2\npaused=maybe\n"))
    }

    @Test
    fun `a moment is read back with its steps and pictures and old pictures go`() = runBlocking {
        val writer = LiveWriter(work.output)
        repeat(8) { writer.moment(case, steps, frame) }

        val moment = readLive(work.output)!!
        val seen = moment.case

        assertEquals(1, moment.density)
        assertEquals(case.id to 8L, seen.id to seen.checkedAt)
        assertEquals(steps, seen.steps)
        assertNotNull(readBytes("${work.output}/${seen.frames.single().layers.single().path}"))
        assertEquals(5, listFiles("${work.output}/live", ".png").size)
    }

    @Test
    fun `a moment says how fine its pictures are`() = runBlocking {
        LiveWriter(work.output).moment(case, steps, frame, density = 2)

        assertEquals(2, readLive(work.output)!!.density)
    }

    @Test
    fun `a run without a control does not wait and a paced one waits for its time`() = runBlocking {
        val start = TimeSource.Monotonic.markNow()
        LiveWriter(work.output).moment(case, steps, frame)
        assertTrue(start.elapsedNow().inWholeMilliseconds < 300)

        writeText(control, LiveControl(delayMs = 300).toText())
        val paced = TimeSource.Monotonic.markNow()
        LiveWriter(work.output, control).moment(case, steps, frame)

        assertTrue(paced.elapsedNow().inWholeMilliseconds >= 300)
    }

    @Test
    fun `a paused run waits until it is asked for the next moment`() = runBlocking {
        writeText(control, LiveControl(paused = true, delayMs = 0).toText())
        var passed = false
        val running = launch {
            LiveWriter(work.output, control).moment(case, steps, frame)
            passed = true
        }

        assertNull(withTimeoutOrNull(300) { running.join() })
        assertEquals(false, passed)
        writeText(control, LiveControl(paused = true, next = 1, delayMs = 0).toText())
        delay(300)

        assertTrue(passed)
    }

    @Test
    fun `the moments of an earlier run do not outlive it`() = runBlocking {
        LiveWriter(work.output).moment(case, steps, frame)

        work.run()

        assertNull(readLive(work.output))
        assertEquals(emptyList(), listFiles("${work.output}/live", ".png"))
    }

    @Test
    fun `the pace is asked of the run on its command line`() {
        val config = GoldenConfig("/c", "/g", "/o", emptyMap())
        val command = config.command("/atlas", "/o/partial", "Button/Primary", "/o/partial/control")

        val options = parseGoldenOptions(command.drop(3).toTypedArray())!!

        assertEquals("/o/partial/control", options.live)
        assertEquals("Button/Primary", options.filter)
        assertNull(parseGoldenOptions(config.command("/atlas").drop(3).toTypedArray())!!.live)
    }

    @Test
    fun `selecting leaves the screen of the check`() {
        val group = sampleGroup()
        val service = AtlasHostService(listOf(group))
        service.view.showCheck = true

        service.select(group, group.entries.first())

        assertEquals(false, service.view.showCheck)
    }
}
