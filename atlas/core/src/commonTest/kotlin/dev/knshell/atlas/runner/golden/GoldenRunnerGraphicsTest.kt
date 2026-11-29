package dev.knshell.atlas.runner.golden

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.atlas.dsl.controls
import dev.knshell.compose.Box
import dev.knshell.compose.Color
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Semantics
import dev.knshell.compose.Tristate
import dev.knshell.compose.background
import dev.knshell.compose.closeComposeWindows
import dev.knshell.compose.focusable
import dev.knshell.compose.hoverBackground
import dev.knshell.compose.launchOnUiThread
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.runComposeWindow
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.inspect.InteractionState
import dev.knshell.inspect.VirtualKeyboard
import dev.knshell.inspect.disableUiTransitions
import dev.knshell.inspect.windowInspector
import dev.knshell.shell.Popup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The golden runner against a real window: states, key presses, popups and expectations. */
class GoldenRunnerGraphicsTest {

    private val catalog = listOf(
        group("Toggle") {
            render { _ ->
                var on by remember { mutableStateOf(false) }
                var open by remember { mutableStateOf(false) }
                Popup(
                    open = open,
                    onDismiss = { open = false },
                    content = { Box(Modifier.testTag("menu").focusable()) { Label("menu") } },
                ) {
                    Box(
                        Modifier.testTag("target")
                            .background(Color.hex(0x303040), transitionMs = 0)
                            .hoverBackground(Color.hex(0x606080))
                            .padding(all = 12)
                            .semantics(Semantics(role = Role.Switch, checked = if (on) Tristate.True else Tristate.False))
                            .focusable()
                            .onKey { event ->
                                when (event.key) {
                                    Key.Space -> on = !on
                                    Key.Down -> open = true
                                    else -> return@onKey false
                                }
                                true
                            },
                    ) { Label(if (on) "on" else "off") }
                }
            }
            story(
                "Keyboard",
                states = listOf(InteractionState.Hover),
                play = Play {
                    focus("target")
                    expect("target").role("switch").checked("false").focused()
                    press(Key.Space)
                    expect("target").checked("true")
                    snapshot("on")
                    press(Key.Down)
                    expect("menu").focused()
                    snapshot("open")
                    snapshot("menu", "menu")
                    press(Key.Escape)
                    expectAbsent("menu")
                    expect("target").focused()
                },
            )
            story("Broken", play = Play { expect("target").checked("true") })
        },
    )

    @Test
    fun `states keys popups and expectations work on the stage`() {
        val sets = controls {
            golden("Only")
            wrap { _, story -> story() }
        }.sets
        val cases = goldenCases(catalog, sets = sets)
        var shown by mutableStateOf<GoldenCase?>(null)
        val shots = mutableListOf<CaseShots>()
        var failure: Throwable? = null
        disableUiTransitions()

        launchOnUiThread {
            try {
                val inspector = windowInspector()
                val keyboard = checkNotNull(VirtualKeyboard.fromEnvironment()) { "run under headless-compositor" }
                cases.forEach { case ->
                    shown = case
                    shots += shoot(inspector, keyboard, case)
                }
            } catch (e: Throwable) {
                failure = e
            } finally {
                closeComposeWindows()
            }
        }
        runComposeWindow("atlas golden test", width = 600, height = 400) { GoldenStage(shown) }

        failure?.let { throw it }
        val (keys, broken) = shots
        assertNull(keys.playFailure)
        assertEquals(listOf("hover", "on", "open", "menu"), keys.extra.map { it.first })
        val pictures = keys.extra.toMap()
        assertFalse(keys.base.contentEquals(pictures.getValue("hover")), "hover must look different")
        assertFalse(keys.base.contentEquals(pictures.getValue("on")), "the toggled switch must look different")
        assertEquals("after the start: target: expected checked true, got false", broken.playFailure)
        assertTrue(broken.extra.isEmpty())

        // A frame for the start and one for each of focus, Space, Down and Escape.
        assertEquals(listOf(0, 1, 2, 3, 4), keys.frames.map { it.moment })
        assertTrue(keys.frames.first().layers.single().picture.isNotEmpty())
        assertNull(keys.frames.first().target)
        val story = keys.frames.first().layers.single().bounds
        assertEquals(0 to 0, story.x to story.y)
        assertFalse(
            keys.frames[1].layers.first().picture.contentEquals(keys.frames[2].layers.first().picture),
            "the frames follow the story",
        )
        // After Down the popup is part of the frame, below the story's trigger, and holds the focus.
        val popup = keys.frames[3].layers[1].bounds
        assertTrue(popup.y >= story.height - 1, "$popup under $story")
        val focused = assertNotNull(keys.frames[3].target)
        assertTrue(focused.y >= popup.y, "$focused inside $popup")
        assertEquals(1, keys.frames[4].layers.size)
        assertEquals(listOf(0), broken.frames.map { it.moment })
        assertEquals(story.width to story.height, broken.frames.single().target!!.let { it.width to it.height })
    }
}
