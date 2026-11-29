package dev.knshell.uikit.components.form

import kotlin.test.Test
import kotlin.test.assertEquals

class UComboboxMatchesTest {
    private val fonts = listOf("Adwaita Sans", "JetBrains Mono", "Noto Sans")

    private fun matches(query: String, value: String?) = uComboboxMatches(fonts, query, value) { it }

    @Test
    fun `lists the items containing the typed text whatever its case`() {
        assertEquals(listOf("Adwaita Sans", "Noto Sans"), matches("sans", null))
        assertEquals(emptyList(), matches("serif", null))
        assertEquals(fonts, matches("", null))
    }

    @Test
    fun `lists all items while the text is the chosen value`() {
        assertEquals(fonts, matches("Noto Sans", "Noto Sans"))
        assertEquals(listOf("JetBrains Mono"), matches("mono", "Noto Sans"))
    }
}
