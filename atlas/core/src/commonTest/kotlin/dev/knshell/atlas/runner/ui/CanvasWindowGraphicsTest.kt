package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.canvas
import dev.knshell.atlas.dsl.group
import dev.knshell.compose.Button
import dev.knshell.atlas.runner.CanvasBackground
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.math.abs

private val widgets = group("Counter", category = "Element") {
    val colour by boolean(true)
    val size by choice(listOf("s", "m"), "s")
    render { args -> Label("${args[colour]} ${args[size]}") }
    story("Playground")
    variants("Sizes") { axis(size) }
    variants("Grid") { axis(size); axis(colour) }
}

private val showcase = canvas("Showcase", category = "Look", rowWidth = 800) {
    section("First") {
        block("live", width = 300) {
            var presses by remember { mutableStateOf(0) }
            Button(modifier = Modifier.testTag("press"), onClick = { presses++ }) { Label("press") }
            Label("pressed $presses", modifier = Modifier.testTag("presses"))
        }
        block("beside", width = 300) { Label("beside") }
        block("below", width = 600) { Label("below") }
    }
    section("Second") {
        include(widgets, "Playground", width = 300)
        include(widgets, "Sizes", width = 300)
        include(widgets, "Grid", width = 400)
    }
}

class CanvasWindowGraphicsTest {

    private val catalog = listOf(showcase, widgets)

    @Test
    fun `a canvas opens from the tree and lays its blocks out in rows`() = atlasUiTest(catalog) {
        inspector.click(node("canvas:Showcase").id)
        settle()
        settle()

        assertNull(service.selection.value)
        assertEquals("blocks: 6", node("canvas:count").text)
        fun block(title: String) = node("canvas:block:$title").bounds
        val live = block("live")
        val beside = block("beside")
        val below = block("below")
        assertEquals(300, live.width)
        assertEquals(live.y, beside.y)
        assertEquals(live.x + live.width + 24, beside.x)
        assertEquals(live.x, below.x)
        assertTrue(below.y >= live.y + live.height + 24, "$below under $live")
        assertTrue(nodes().any { it.text == "true s" }, "the included story takes the default args")
        assertTrue(nodes().any { it.text == "false m" }, "the included table renders every cell")

        inspector.click(node("press").id)
        settle()
        assertEquals("pressed 1", node("presses").text)
    }

    @Test
    fun `a canvas is moved and zoomed from the keyboard and the bar and keeps its place`() = atlasUiTest(catalog) {
        service.open(showcase)
        settle()
        settle()
        val start = node("canvas:block:live").bounds

        keyboard.press(Key.Right)
        keyboard.press(Key.Down)
        settle()
        val moved = node("canvas:block:live").bounds
        assertEquals(start.x - 64 to start.y - 64, moved.x to moved.y)

        inspector.click(node("canvas:zoom:in").id)
        settle()
        keyboard.chord('0', ctrl = true)
        settle()
        assertEquals(1f, service.canvasView(showcase).scale)
        inspector.click(node("canvas:zoom:out").id)
        settle()
        assertEquals("80%", node("canvas:zoom:reset").let { button -> button.children.flatMap { it.children }.mapNotNull { it.text }.single() })
        assertTrue(abs(node("canvas:block:live").bounds.width - 240) <= 1)

        inspector.click(node("canvas:zoom:fit").id)
        settle()
        val view = node("canvas:view").bounds
        val last = node("canvas:block:Counter / Grid").bounds
        assertTrue(last.y + last.height <= view.y + view.height, "$last inside $view")

        assertEquals(CanvasBackground.Dots, service.view.canvasBackground)
        inspector.click(node("canvas:background").id)
        settle()
        assertEquals(CanvasBackground.Paper, service.view.canvasBackground)
        assertEquals("Paper", service.memory(null).canvasBackground)
        repeat(2) { inspector.click(node("canvas:background").id) }
        settle()
        assertEquals(CanvasBackground.Dots, service.view.canvasBackground)

        val kept = service.canvasView(showcase).scale
        inspector.click(node("canvas:open:Counter / Sizes").id)
        settle()
        assertEquals("Counter/Sizes", selected)
        assertNull(find("canvas"))
        service.open(showcase)
        settle()
        assertEquals(kept, service.canvasView(showcase).scale)
    }
}
