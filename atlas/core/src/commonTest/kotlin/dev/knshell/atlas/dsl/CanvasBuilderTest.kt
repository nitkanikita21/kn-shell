package dev.knshell.atlas.dsl

import dev.knshell.atlas.core.CanvasContent
import dev.knshell.atlas.core.canvasRows
import dev.knshell.atlas.sampleGroup
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class CanvasBuilderTest {

    private val button = sampleGroup()

    @Test
    fun `sections and loose blocks keep the order they are declared in`() {
        val showcase = canvas("Kit", category = "Showcase") {
            block("first") {}
            section("Buttons") {
                block("actions", width = 500) {}
                include(button, "sizes", width = 700)
            }
            block("last") {}
        }

        assertEquals("Showcase", showcase.category)
        assertEquals(listOf(null, "Buttons", null), showcase.sections.map { it.title })
        assertEquals(listOf("first", "actions", "Button / Sizes", "last"), showcase.blocks.map { it.title })
        assertEquals(listOf(DEFAULT_BLOCK_WIDTH, 500, 700, DEFAULT_BLOCK_WIDTH), showcase.blocks.map { it.width })
        val included = assertIs<CanvasContent.Included>(showcase.blocks[2].content)
        assertEquals("Sizes", included.entry.name)
        assertNull(canvas("Empty") {}.sections.firstOrNull())
    }

    @Test
    fun `an unknown entry a repeated title and a width of nothing are refused`() {
        val unknown = assertFailsWith<IllegalArgumentException> { canvas("Kit") { include(button, "Nope") } }
        assertContains(unknown.message!!, "it has: Primary, Sizes, Matrix")

        val twice = assertFailsWith<IllegalArgumentException> {
            canvas("Kit") {
                block("One") {}
                section("s") { block("one") {} }
            }
        }
        assertContains(twice.message!!, "two blocks are titled")

        assertFailsWith<IllegalArgumentException> { canvas("Kit") { block("thin", width = 0) {} } }
        assertFailsWith<IllegalArgumentException> { canvas("Kit", rowWidth = 0) {} }
    }

    @Test
    fun `blocks fill a row while they fit with the gaps between them`() {
        val blocks = canvas("Kit") {
            block("a", width = 400) {}
            block("b", width = 400) {}
            block("c", width = 300) {}
            block("wide", width = 2000) {}
            block("d", width = 100) {}
        }.blocks

        fun rows(width: Int) = canvasRows(blocks, width, gap = 20).map { row -> row.map { it.title } }

        // 400 + 20 + 400 + 20 + 300 is exactly 1140.
        assertEquals(listOf(listOf("a", "b", "c"), listOf("wide"), listOf("d")), rows(1140))
        assertEquals(listOf(listOf("a", "b"), listOf("c"), listOf("wide"), listOf("d")), rows(1139))
        assertEquals(emptyList(), canvasRows(emptyList(), 100, 20))
    }
}
