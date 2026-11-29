package dev.knshell.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.knshell.compose.Button
import dev.knshell.compose.Column
import dev.knshell.compose.Key
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Semantics
import dev.knshell.compose.TextArea
import dev.knshell.compose.onSecondaryClick
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextAreaGraphicsTest {

    @Test
    fun `a text area reports what the user types and shows what the caller sets`(): Unit {
        var value by mutableStateOf("one")
        val heard = mutableListOf<String>()
        uiTest({
            Column {
                TextArea(value, Modifier.testTag("area")) { value = it; heard += it }
                Button("next", Modifier.testTag("next"))
            }
        }) {
            assertEquals("one", node("area").text)
            assertEquals("textbox", node("area").role)

            value = "two\nlines"
            settle()
            assertEquals("two\nlines", node("area").text)
            assertTrue(heard.isEmpty(), "a value set by the caller is not an edit: $heard")

            inspector.setText(node("area").id, "typed")
            settle()
            assertEquals(listOf("typed"), heard)
        }
    }

    @Test
    fun `tab leaves a text area instead of typing a tab`(): Unit {
        var value by mutableStateOf("")
        uiTest({
            Column {
                TextArea(value, Modifier.testTag("area")) { value = it }
                Button("next", Modifier.testTag("next"))
            }
        }) {
            inspector.focus(node("area").id)
            settle()
            keyboard.type("ab")
            settle()
            keyboard.press(Key.Enter)
            settle()
            keyboard.press(Key.Tab)
            settle()
            assertEquals("ab\n", value)
            assertEquals(listOf("next"), focused())
        }
    }

    @Test
    fun `the new roles and the level reach the inspector and a secondary click is heard`(): Unit {
        var clicks = 0
        uiTest({
            Column(
                modifier = Modifier.testTag("item")
                    .semantics(Semantics(role = Role.TreeItem, level = 2))
                    .onSecondaryClick { _, _ -> clicks++ },
            ) {
                Column(modifier = Modifier.testTag("meter").semantics(Semantics(role = Role.Meter, valueNow = 3.0))) {}
            }
        }) {
            assertEquals("treeitem", node("item").role)
            assertEquals("2", node("item").states["level"])
            assertEquals("meter", node("meter").role)

            inspector.secondaryClick(node("item").id)
            settle()
            assertEquals(1, clicks)
        }
    }
}
