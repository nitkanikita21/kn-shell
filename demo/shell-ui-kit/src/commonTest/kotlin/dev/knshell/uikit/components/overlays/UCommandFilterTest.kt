package dev.knshell.uikit.components.overlays

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UCommandFilterTest {

    private val groups = listOf(
        UCommandGroup(
            "File",
            listOf(
                UCommand("new", "New window", keywords = listOf("create", "tab")),
                UCommand("open", "Open file"),
            ),
        ),
        UCommandGroup(
            "View",
            listOf(
                UCommand("dark", "Use dark theme", keywords = listOf("night")),
                UCommand("light", "Use light theme"),
            ),
        ),
    )

    private fun ids(result: List<UCommandGroup>): List<String> = result.flatMap { it.commands }.map { it.id }

    @Test
    fun `an empty query keeps every command in its order`() {
        assertEquals(listOf("new", "open", "dark", "light"), ids(uCommandFilter(groups, "")))
        assertEquals(listOf("new", "open", "dark", "light"), ids(uCommandFilter(groups, "   ")))
    }

    @Test
    fun `every word of the query must occur in the label`() {
        assertEquals(listOf("dark"), ids(uCommandFilter(groups, "dark theme")))
        assertTrue(uCommandFilter(groups, "dark light").isEmpty())
    }

    @Test
    fun `matching ignores case and extra spaces`() {
        assertEquals(listOf("open"), ids(uCommandFilter(groups, "  OPEN  ")))
    }

    @Test
    fun `keywords are searched as well as the label`() {
        assertEquals(listOf("dark"), ids(uCommandFilter(groups, "night")))
        assertEquals(listOf("new"), ids(uCommandFilter(groups, "create")))
    }

    @Test
    fun `each word may match the label or a keyword`() {
        assertEquals(listOf("new"), ids(uCommandFilter(groups, "new tab")))
    }

    @Test
    fun `groups without a matching command are dropped`() {
        val result = uCommandFilter(groups, "create")
        assertEquals(listOf("File"), result.map { it.title })
        assertEquals(listOf("new"), result.single().commands.map { it.id })
    }

    @Test
    fun `a query that matches nothing leaves no groups`() {
        assertTrue(uCommandFilter(groups, "zzz").isEmpty())
    }
}
