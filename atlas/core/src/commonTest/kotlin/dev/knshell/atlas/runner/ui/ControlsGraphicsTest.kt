package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.core.arg.hexOf
import dev.knshell.atlas.dsl.canvas
import dev.knshell.atlas.dsl.controls
import dev.knshell.atlas.dsl.group
import dev.knshell.compose.Button
import dev.knshell.compose.Color
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private val LocalLook = compositionLocalOf { "bare" }

private val look = controls {
    section("Theme", "What the stories read.")
    val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
    val accent by color("Accent", Color.hex(0x2EC27E), listOf(Color.hex(0xFF0000)), hint = "Any colour.")
    val radius by int("Corners", 8, 0..24)
    golden("Dark")
    golden("Light") { mode set "Light" }
    wrap { v, story ->
        CompositionLocalProvider(LocalLook provides "${v[mode]} ${hexOf(v[accent])} ${v[radius]}") { story() }
    }
}

private val widgets = group("Counter", category = "Element") {
    val name by string("n")
    render { _ ->
        var presses by remember { mutableStateOf(0) }
        Button(modifier = Modifier.testTag("press"), onClick = { presses++ }) { Label("press") }
        Label("${LocalLook.current}, pressed $presses", modifier = Modifier.testTag("seen"))
    }
    story("Playground")
}

private val screens = canvas("Screens", category = "Look") {
    block("one", width = 220) { Label(LocalLook.current, modifier = Modifier.testTag("block")) }
}

class ControlsGraphicsTest {

    @Test
    fun `the panel changes what surrounds a story and the story keeps its state`() =
        atlasUiTest(listOf(widgets, screens), controls = look) {
            assertEquals("Dark #2EC27E 8, pressed 0", node("seen").text)
            // The controls come above the args.
            assertNotNull(find("control:mode"))
            assertNotNull(find("arg:name"))
            inspector.click(node("press").id)
            settle()

            inspector.click(node("set:Light").id)
            settle()
            assertEquals("Light #2EC27E 8, pressed 1", node("seen").text)

            inspector.setValue(node("control:radius").id, 0f)
            settle()
            inspector.click(node("control:accent:#FF0000").id)
            settle()
            assertEquals("Light #FF0000 0, pressed 1", node("seen").text)

            // Half a colour changes nothing, a whole one does.
            inspector.setText(node("control:accent").id, "#0000")
            settle()
            assertEquals("Light #FF0000 0, pressed 1", node("seen").text)
            inspector.setText(node("control:accent").id, "#0000ff")
            settle()
            assertEquals("Light #0000FF 0, pressed 1", node("seen").text)

            inspector.click(node("controls:reset").id)
            settle()
            assertEquals("Dark #2EC27E 8, pressed 1", node("seen").text)
        }

    @Test
    fun `a canvas has the controls too and Ctrl J hides them`() =
        atlasUiTest(listOf(widgets, screens), controls = look) {
            service.open(screens)
            settle()
            settle()
            assertNull(find("arg:name"))
            inspector.click(node("set:Light").id)
            settle()
            assertEquals("Light #2EC27E 8", node("block").text)

            keyboard.chord('j', ctrl = true)
            settle()
            assertNull(find("args-panel"))
            inspector.click(node("view:args").id)
            settle()
            assertNotNull(find("control:radius"))
        }

    @Test
    fun `without controls a canvas has no panel`() = atlasUiTest(listOf(widgets, screens)) {
        service.open(screens)
        settle()
        assertNull(find("args-panel"))
        assertNull(find("view:args"))
        assertEquals("bare", node("block").text)
    }
}
