package dev.knshell.atlas.runner.ui

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.atlas.play.PlayStep
import dev.knshell.atlas.runner.MainTab
import dev.knshell.atlas.runner.golden.CaseResult
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.FrameLayer
import dev.knshell.atlas.runner.golden.GoldenConfig
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.GoldenReport
import dev.knshell.atlas.runner.golden.PlayFrame
import dev.knshell.atlas.runner.golden.Workspace
import dev.knshell.atlas.runner.golden.redPng
import dev.knshell.atlas.runner.golden.writeBytes
import dev.knshell.atlas.runner.golden.writeText
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.inspect.NodeBounds
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val scripted = group("Tabs") {
    render { _ -> Label("tabs") }
    story("Keyboard", play = Play { })
}

/** A controller that read a report of a script failing at its second action. */
private fun failedRun(): GoldenController {
    val workspace = Workspace()
    val frames = (0..2).map { moment ->
        writeBytes("${workspace.output}/steps/$moment.png", redPng)
        PlayFrame(
            moment,
            listOf(FrameLayer("steps/$moment.png", NodeBounds(0, 0, 40, 20))),
            target = NodeBounds(2, 2, 10, 8).takeIf { moment > 0 },
        )
    }
    val steps = listOf(
        PlayStep("expect a: role tab", target = "a"),
        PlayStep("focus a", action = true, target = "a"),
        PlayStep("expect a: focused", target = "a"),
        PlayStep("press Right", action = true),
        PlayStep("expect b: selected true", error = "b: expected selected true, got false", target = "b"),
    )
    val report = GoldenReport(
        goldens = workspace.goldens,
        output = workspace.output,
        record = false,
        binary = "b",
        environment = null,
        recorded = null,
        total = 1,
        finished = true,
        cases = listOf(
            CaseResult("Tabs/Keyboard", "Tabs/Keyboard", "Tabs/Keyboard.png", CaseStatus.Same, steps = steps, frames = frames),
        ),
    )
    writeText("${workspace.output}/report.json", report.toJson())
    return GoldenController(
        config = { GoldenConfig("compositor", workspace.goldens, workspace.output, emptyMap()) },
        binaryStamp = "b",
        ownBinary = "",
    )
}

class ScriptPlayerGraphicsTest {

    @Test
    fun `the player opens on the failure walks with the keyboard and plays`() =
        atlasUiTest(listOf(scripted), failedRun()) {
            service.view.tab = MainTab.Script
            settle()
            settle()

            fun position() = node("script:position").text
            assertEquals("step 2 of 2", position())
            assertEquals("b: expected selected true, got false", node("script:error").text)
            val frame = node("script:frame").bounds
            val outline = node("script:target").bounds
            // Three pixels around the target, which is 2 right and 2 down in the story.
            assertEquals(16 to 14, outline.width to outline.height)
            assertEquals(true, outline.x >= frame.x && outline.y >= frame.y)

            keyboard.press(Key.Left)
            settle()
            assertEquals("step 1 of 2", position())
            assertNull(find("script:error"))

            keyboard.press(Key.Home)
            settle()
            assertEquals("step 0 of 2", position())
            assertNull(find("script:target"))

            inspector.click(node("script:tick:2").id)
            settle()
            assertEquals("step 2 of 2", position())
            inspector.click(node("script:zoom:2").id)
            settle()
            assertEquals(32 to 28, node("script:target").bounds.let { it.width to it.height })

            // From the last moment, playing starts over and stops at the end.
            inspector.click(node("script:play").id)
            settle()
            assertEquals("step 0 of 2", position())
            delay(2300)
            settle()
            assertEquals("step 2 of 2", position())
            assertEquals(false, service.view.player.playing)
        }
}
