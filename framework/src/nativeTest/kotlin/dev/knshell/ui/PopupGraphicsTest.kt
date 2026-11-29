@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.knshell.compose.Box
import dev.knshell.compose.Button
import dev.knshell.compose.Column
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.OverlayHost
import dev.knshell.compose.Portal
import dev.knshell.compose.Stack
import dev.knshell.compose.focusable
import dev.knshell.compose.size
import dev.knshell.compose.testTag
import dev.knshell.shell.Popup
import dev.knshell.shell.PopupAlign
import dev.knshell.shell.PopupSide
import dev.knshell.shell.ShellRuntime
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.reinterpret
import kn.gtk.GtkLabel
import kn.gtk.GtkWidget
import kn.gtk.gtk_label_get_text
import kn.gtk.gtk_widget_get_first_child
import kn.gtk.gtk_widget_get_next_sibling
import kotlinx.cinterop.toKString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val LocalWord = compositionLocalOf { "default" }

class PopupGraphicsTest {

    @Test
    fun `closing a popup inside popups gives the focus back to its anchor at every depth`(): Unit {
        var outer by mutableStateOf(false)
        var middle by mutableStateOf(false)
        var inner by mutableStateOf(false)
        uiTest({
            Popup(
                open = outer,
                onDismiss = { outer = false },
                content = {
                    Popup(
                        open = middle,
                        onDismiss = { middle = false },
                        side = PopupSide.Right,
                        content = {
                            Popup(
                                open = inner,
                                onDismiss = { inner = false },
                                side = PopupSide.Right,
                                content = { Button("leaf", Modifier.testTag("leaf")) },
                            ) { Button("second", Modifier.testTag("second")) }
                        },
                    ) { Button("first", Modifier.testTag("first")) }
                },
            ) { Button("trigger", Modifier.testTag("trigger").focusable(autofocus = true)) }
        }) {
            outer = true
            settle(400)
            assertEquals(listOf("first"), focused())
            middle = true
            settle(400)
            assertEquals(listOf("second"), focused())
            inner = true
            settle(400)
            assertEquals(listOf("leaf"), focused())

            inner = false
            settle(400)
            assertEquals(listOf("second"), focused(), "after closing the innermost")
            middle = false
            settle(400)
            assertEquals(listOf("first"), focused(), "after closing the middle one")
        }
    }

    @Test
    fun `a popup shows the locals of its place is inspectable and closes with Escape`() {
        var open by mutableStateOf(false)
        var word by mutableStateOf("provided")
        uiTest({
            CompositionLocalProvider(LocalWord provides word) {
                Popup(
                    open = open,
                    onDismiss = { open = false },
                    content = {
                        Box(Modifier.testTag("inside").focusable()) {
                            Label(LocalWord.current, modifier = Modifier.testTag("word"))
                        }
                    },
                ) {
                    Box(Modifier.testTag("trigger").focusable(autofocus = true)) { Label("open") }
                }
            }
        }) {
            assertFalse(exists("word"))
            open = true
            settle(400)

            assertEquals("provided", node("word").text)
            assertEquals(listOf("inside"), focused())
            assertTrue(inspector.screenshot(node("inside").id).isNotEmpty())

            word = "changed"
            settle()
            assertEquals("changed", node("word").text)

            keyboard.press(Key.Escape)
            settle(300)
            assertFalse(open)
            assertFalse(exists("word"))
            assertEquals(listOf("trigger"), focused())
        }
    }

    @Test
    fun `popups gives the picture of an open popup and its place beside the trigger`() {
        var open by mutableStateOf(false)
        var align by mutableStateOf(PopupAlign.Start)
        uiTest({
            Column(modifier = Modifier.testTag("host")) {
                Popup(
                    open = open,
                    onDismiss = { open = false },
                    align = align,
                    content = { Box(Modifier.size(200, 30).testTag("inside").focusable()) { Label("menu") } },
                ) {
                    Box(Modifier.size(120, 24).testTag("trigger").focusable()) { Label("open") }
                }
            }
        }) {
            assertTrue(inspector.popups(node("host").id).isEmpty())

            open = true
            settle(400)

            val popup = inspector.popups(node("host").id).single()
            assertTrue(popup.png.isNotEmpty())
            val trigger = node("trigger").bounds
            val host = node("host").bounds
            // Below the trigger and starting with it, which is how a popup opens by default. The
            // popover of GTK keeps a few pixels around its content.
            assertTrue(abs(popup.bounds.x - (trigger.x - host.x)) <= 8, "${popup.bounds} starts with $trigger")
            assertTrue(popup.bounds.y >= trigger.y + trigger.height - host.y, "${popup.bounds} under $trigger")
            assertTrue(popup.bounds.y <= trigger.y + trigger.height - host.y + 20, "${popup.bounds} under $trigger")
            // The widgets of the popup are reported at the same place.
            assertEquals(popup.bounds.x + host.x to popup.bounds.y + host.y, node("inside").bounds.let { it.x to it.y })

            open = false
            settle()
            align = PopupAlign.End
            open = true
            settle(400)
            val ending = inspector.popups(node("host").id).single().bounds
            assertTrue(
                abs(ending.x + ending.width - (trigger.x + trigger.width - host.x)) <= 8,
                "$ending ends with $trigger",
            )
        }
    }

    @Test
    fun `a portal is drawn in the overlay host with the locals of its place`() {
        var shown by mutableStateOf(false)
        uiTest({
            OverlayHost {
                Column {
                    CompositionLocalProvider(LocalWord provides "from inside") {
                        Label("base")
                        if (shown) Portal { Label(LocalWord.current, modifier = Modifier.testTag("layer")) }
                    }
                }
            }
        }) {
            shown = true
            settle()
            assertEquals("from inside", node("layer").text)
            shown = false
            settle()
            assertFalse(exists("layer"))
        }
    }

    @Test
    fun `a child composed later still paints at its place in a Stack`() {
        var first by mutableStateOf(false)
        uiTest({
            Stack {
                if (first) Label("below")
                Label("above")
            }
        }) {
            first = true
            settle()

            val stack = ShellRuntime.instance().firstWindowRoot()!!.children.single().widget
            assertEquals(listOf("below", "above"), labels(stack))
        }
    }

    private fun labels(parent: CPointer<GtkWidget>): List<String> =
        generateSequence(gtk_widget_get_first_child(parent)) { gtk_widget_get_next_sibling(it) }
            .map { gtk_label_get_text(it.reinterpret<GtkLabel>())!!.toKString() }
            .toList()
}
