package dev.knshell.atlas.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MomentsTest {

    private fun action(text: String, error: String? = null) = PlayStep(text, error = error, action = true)

    @Test
    fun `every action starts a moment and takes what follows it`() {
        val found = moments(
            listOf(
                PlayStep("expect a: role tab"),
                action("focus a"),
                PlayStep("expect a: focused"),
                PlayStep("snapshot «on»", snapshot = "on"),
                action("press Right"),
                PlayStep("expect b: selected true", error = "no"),
            ),
        )

        assertEquals(listOf(0, 1, 2), found.map { it.number })
        assertNull(found[0].action)
        assertEquals(listOf("expect a: role tab"), found[0].checks.map { it.text })
        assertEquals("focus a", found[1].action?.text)
        assertEquals(2, found[1].checks.size)
        assertEquals(listOf(null, null, "no"), found.map { it.error })
    }

    @Test
    fun `there is a start even without checks and a failed action is its own moment`() {
        val found = moments(listOf(action("click gone", error = "nothing is tagged gone")))

        assertEquals(2, found.size)
        assertEquals(emptyList(), found[0].checks)
        assertEquals("nothing is tagged gone", found[1].error)
        assertEquals(1, moments(emptyList()).size)
    }

    @Test
    fun `a moment has a few characters for its key cap`() {
        fun cap(text: String) = momentCap(Moment(1, action(text), emptyList()))

        assertEquals("→", cap("press Right"))
        assertEquals("⇧ Tab", cap("press Shift+Tab"))
        assertEquals("Ctrl+Home", cap("press Ctrl+Home"))
        assertEquals("Esc", cap("press Escape"))
        assertEquals("click", cap("click save"))
        assertEquals("type", cap("type \"ab\""))
        assertEquals("focus", cap("focus a"))
        assertEquals("start", momentCap(Moment(0, null, emptyList())))
    }
}
