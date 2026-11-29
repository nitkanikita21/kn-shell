package dev.knshell.atlas.runner.ui

import dev.knshell.atlas.runner.golden.RenderEnvironment
import dev.knshell.inspect.NodeBounds
import dev.knshell.atlas.runner.golden.readText
import dev.knshell.atlas.runner.golden.PlayFrame
import dev.knshell.atlas.runner.golden.LiveControl
import dev.knshell.atlas.runner.golden.FrameLayer
import dev.knshell.atlas.play.PlayStep
import dev.knshell.atlas.play.Play
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.runner.golden.CaseResult
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.GoldenConfig
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.GoldenReport
import dev.knshell.atlas.runner.golden.LatestShot
import dev.knshell.atlas.runner.golden.Workspace
import dev.knshell.atlas.runner.golden.bluePng
import dev.knshell.atlas.runner.golden.writeBytes
import dev.knshell.atlas.runner.golden.writeText
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.delay
import platform.posix.chmod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val scripted = group("Dialog") {
    render { _ -> Label("dialog") }
    story("Opens", play = Play { })
}

private val menu = group("Menu") {
    render { _ -> Label("menu") }
    story("Open")
    story("Closed")
}

/**
 * A check driven from the window. A script stands in for the compositor: it writes the report of a
 * run that got one case of two done, and then goes on until it is stopped.
 */
@OptIn(ExperimentalForeignApi::class)
class CheckWindowGraphicsTest {

    private val work = Workspace()

    /** With [live] the run is in the middle of a script of one story. */
    private fun controller(live: Boolean = false): GoldenController {
        val partial = "${work.output}/partial"
        val report = GoldenReport(
            goldens = work.goldens,
            output = partial,
            record = false,
            binary = "build-1",
            environment = null,
            recorded = null,
            total = 2,
            finished = false,
            cases = listOf(CaseResult("Menu/Open", "Menu/Open", "Menu/Open.png", CaseStatus.New, width = 2, height = 2)),
            latest = LatestShot("latest/1.png", "Menu/Open", "Menu/Open", 2, 2),
        )
        val prepared = "${work.output}/prepared.json"
        writeText(prepared, (if (live) report.copy(total = 1, cases = emptyList(), latest = null) else report).toJson())
        val moment = report.copy(
            // Only the moment knows how fine its picture is: the report of the run does not yet.
            environment = RenderEnvironment(listOf(RenderEnvironment.SCALE_KEY to "2")),
            cases = listOf(
                CaseResult(
                    "Dialog/Opens",
                    "Dialog/Opens",
                    "Dialog/Opens.png",
                    CaseStatus.Same,
                    steps = listOf(PlayStep("click open", action = true), PlayStep("press Escape", action = true)),
                    frames = listOf(PlayFrame(1, listOf(FrameLayer("live/1-0.png", NodeBounds(0, 0, 1, 1))))),
                    checkedAt = 1,
                ),
            ),
        )
        writeBytes("$partial/live/1-0.png", bluePng)
        val shown = "${work.output}/moment.json"
        writeText(shown, moment.toJson())
        writeBytes("$partial/latest/1.png", bluePng)
        writeBytes("$partial/Menu/Open.actual.png", bluePng)
        val script = "${work.output}/compositor.sh"
        // `exec`, so that stopping the process stops what is waiting.
        val show = if (live) "cp $shown $partial/live.json\n" else ""
        writeText(script, "#!/bin/sh\n${show}cp $prepared $partial/report.json\nexec sleep 30\n")
        chmod(script, 0b111101101u)
        val config = GoldenConfig(script, work.goldens, work.output, emptyMap())
        return GoldenController(config = { config }, binaryStamp = "build-1", ownBinary = "/atlas")
    }

    @Test
    fun `a check of everything is asked about and shows where it is until it is stopped`() {
        val golden = controller()
        atlasUiTest(listOf(menu), golden) {
            // Asked, not started.
            inspector.click(node("golden:check").id)
            settle()
            assertEquals("варіантів stories: 2", node("confirm:cost").text)
            assertFalse(golden.running)
            keyboard.press(Key.Escape)
            settle()
            assertNull(find("confirm"))
            assertFalse(golden.running)

            inspector.click(node("golden:check").id)
            settle()
            inspector.click(node("confirm:cancel").id)
            settle()
            assertNull(find("confirm"))

            inspector.click(node("golden:check").id)
            settle()
            keyboard.press(Key.Enter)
            settle()
            assertNull(find("confirm"))
            assertTrue(golden.running)
            repeat(50) { if (golden.current == null) delay(100) }
            settle()

            // The check has the main part of the window; the sidebar keeps a glance at it.
            assertNotNull(find("check"))
            assertEquals("1 / 2", node("golden:progress").text)
            assertNotNull(find("golden:bar"))
            assertEquals("Menu/Open", node("golden:latest-caption").text)
            assertNotNull(find("golden:latest"))
            assertEquals("Відмінності: 1", node("check:count").text)
            assertEquals("Перевірка: 1 / 2", node("golden:running-text").text)
            // The tree says which story the check is in, and already what it found.
            assertNotNull(find("checking:Menu/Open"))

            // A story can be looked at meanwhile, and the glance leads back.
            inspector.click(node("story:Menu/Closed").id)
            settle()
            assertNull(find("check"))
            inspector.click(node("golden:running").id)
            settle()
            assertNotNull(find("check"))

            inspector.click(node("golden:stop").id)
            repeat(50) { if (golden.running) delay(100) }
            settle()

            assertFalse(golden.running)
            assertNull(golden.problem)
            assertEquals("зупинено: перевірено 1 з 2", node("golden:message").text)
            assertNull(find("golden:progress"))
            assertNull(find("checking:Menu/Open"))
            assertNotNull(find("badge:Menu/Open"))
            // The screen stays with what was found.
            assertEquals("нових: 1", node("check:summary").text)
            // The pictures of what was checked are where the report now is.
            assertEquals(work.output, golden.report!!.output)
            assertNotNull(dev.knshell.atlas.runner.golden.readBytes("${work.output}/Menu/Open.actual.png"))

            // A found difference leads to the story's tab of differences.
            inspector.click(node("check:diff:Menu/Open").id)
            settle()
            assertNull(find("check"))
            assertEquals("Menu/Open", selected)
            assertNotNull(find("diff"))
            // The pictures of the test are 2 by 2 pixels.
            inspector.click(node("diff:zoom:4").id)
            settle()
            assertEquals(4, service.view.diffZoom)
        }
    }

    @Test
    fun `a script run live shows its steps and takes the pace from the window`() {
        val golden = controller(live = true)
        atlasUiTest(listOf(scripted), golden) {
            inspector.click(node("view:script").id)
            settle()
            inspector.click(node("script:live").id)
            repeat(50) { if (golden.current?.moment == null) delay(100) }
            settle()

            // It runs where the script is, not on the screen of a check.
            assertNull(find("check"))
            assertNotNull(find("script:live-view"))
            // Without golden sets there is nothing to name the variant by.
            assertEquals("Наживо", node("script:live:subject").text)
            assertNotNull(find("script:step:1"))
            // The action that is logged but not yet pictured is not listed.
            assertNull(find("script:step:2"))
            assertNotNull(find("script:frame"))
            assertEquals(1, golden.report?.density ?: 1)
            // A picture of 2 by 2 pixels that shows 1 by 1 of the story takes 1 by 1, not twice it.
            assertEquals(2, golden.current!!.moment!!.density)
            val picture = node("script:picture").bounds
            assertEquals(1 to 1, picture.width to picture.height)

            val control = "${work.output}/partial/control"
            fun asked() = LiveControl.parse(readText(control)!!)
            assertEquals(LiveControl(), asked())
            inspector.click(node("script:live:pause").id)
            settle()
            assertTrue(asked().paused)
            inspector.click(node("script:live:next").id)
            inspector.click(node("script:live:speed:350").id)
            settle()
            assertEquals(LiveControl(paused = true, next = 1, delayMs = 350), asked())

            inspector.click(node("script:live:stop").id)
            repeat(50) { if (golden.running) delay(100) }
            settle()
            assertNull(golden.live)
            assertNull(find("script:live-view"))
        }
    }

    @Test
    fun `a stopped check keeps what was written to disk since the window read it`() {
        val golden = controller()
        // A run elsewhere finishes after the window was opened.
        val elsewhere = GoldenReport(
            goldens = work.goldens,
            output = work.output,
            record = false,
            binary = "build-1",
            environment = null,
            recorded = null,
            total = 1,
            finished = true,
            cases = listOf(CaseResult("Menu/Closed", "Menu/Closed", "Menu/Closed.png", CaseStatus.Same)),
        )
        writeText("${work.output}/report.json", elsewhere.toJson())
        atlasUiTest(listOf(menu), golden) {
            service.startCheck(golden)
            repeat(50) { if (golden.current == null) delay(100) }
            golden.stop()
            repeat(50) { if (golden.running) delay(100) }
            settle()

            assertEquals(listOf("Menu/Closed", "Menu/Open"), golden.report!!.cases.map { it.id }.sorted())
        }
    }

    @Test
    fun `folding the tree is a button beside the search`() = atlasUiTest(listOf(menu)) {
        val search = node("search").bounds
        val fold = node("tree:fold").bounds
        assertTrue(fold.x > search.x + search.width - 1 && fold.y < search.y + search.height, "$fold beside $search")
        assertNotNull(find("story:Menu/Open"))
        inspector.click(node("tree:fold").id)
        settle()
        assertNull(find("story:Menu/Open"))
    }
}
