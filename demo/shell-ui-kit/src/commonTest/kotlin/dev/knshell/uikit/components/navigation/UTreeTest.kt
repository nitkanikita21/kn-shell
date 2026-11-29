package dev.knshell.uikit.components.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UTreeTest {

    private val tree = listOf(
        UTreeNode(
            value = "a",
            label = "A",
            children = listOf(
                UTreeNode(value = "a1", label = "A1", children = listOf(UTreeNode(value = "a1x", label = "A1x"))),
                UTreeNode(value = "a2", label = "A2"),
            ),
        ),
        UTreeNode(value = "b", label = "B"),
    )

    @Test
    fun `only the top level shows while nothing is expanded`() {
        val rows = flattenUTree(tree, emptySet())
        assertEquals(listOf("a", "b"), rows.map { it.value })
        assertTrue(rows[0].hasChildren)
        assertFalse(rows[0].expanded)
        assertFalse(rows[1].hasChildren)
    }

    @Test
    fun `children follow an expanded parent with their level and parent`() {
        val rows = flattenUTree(tree, setOf("a"))
        assertEquals(listOf("a", "a1", "a2", "b"), rows.map { it.value })
        assertEquals(listOf(1, 2, 2, 1), rows.map { it.level })
        assertEquals(listOf(null, "a", "a", null), rows.map { it.parent })
        assertTrue(rows[0].expanded)
        assertTrue(rows[1].hasChildren)
        assertFalse(rows[1].expanded)
    }

    @Test
    fun `a node under a closed parent stays hidden even when it is in expanded`() {
        val rows = flattenUTree(tree, setOf("a1"))
        assertEquals(listOf("a", "b"), rows.map { it.value })
    }

    @Test
    fun `nested parents show their children when all of them are expanded`() {
        val rows = flattenUTree(tree, setOf("a", "a1"))
        assertEquals(listOf("a", "a1", "a1x", "a2", "b"), rows.map { it.value })
        assertEquals(3, rows[2].level)
        assertEquals("a1", rows[2].parent)
        assertFalse(rows[2].hasChildren)
        assertFalse(rows[2].expanded)
    }

    @Test
    fun `a leaf is never expanded even when its value is in expanded`() {
        val rows = flattenUTree(tree, setOf("b"))
        assertFalse(rows.last().expanded)
        assertEquals(listOf("a", "b"), rows.map { it.value })
    }
}
