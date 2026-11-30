package dev.knshell.app.core.commands

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TokenizerTest {

    @Test
    fun plainWordsAreSplitOnWhitespace() {
        assertEquals(listOf("bar", "toggle", "main"), tokenize("  bar\ttoggle   main "))
    }

    @Test
    fun doubleQuotesKeepSpacesAndDropTheQuotes() {
        assertEquals(listOf("workspaces", "focus", "work 1"), tokenize("workspaces focus \"work 1\""))
    }

    @Test
    fun singleQuotesKeepSpacesAndDropTheQuotes() {
        assertEquals(listOf("a b", "c"), tokenize("'a b' c"))
    }

    @Test
    fun backslashEscapesTheNextCharacter() {
        assertEquals(listOf("a b", "\"q\""), tokenize("a\\ b \\\"q\\\""))
    }

    @Test
    fun backslashIsLiteralInsideSingleQuotes() {
        assertEquals(listOf("a\\nb"), tokenize("'a\\nb'"))
    }

    @Test
    fun emptyQuotesAreAnEmptyToken() {
        assertEquals(listOf("x", ""), tokenize("x \"\""))
    }

    @Test
    fun emptyLineHasNoTokens() {
        assertEquals(emptyList(), tokenize(""))
        assertEquals(emptyList(), tokenize("   "))
    }

    @Test
    fun unterminatedQuoteThrows() {
        val error = assertFailsWith<IllegalArgumentException> { tokenize("bar \"toggle") }
        assertEquals("Unterminated quote", error.message)
    }
}
