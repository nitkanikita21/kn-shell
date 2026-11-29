package dev.knshell.atlas.processor

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CatalogSourceTest {

    private val button = Declaration("stories.element", "button")
    private val root = Declaration("", "loose")
    private val keyword = Declaration("stories.object", "fun")

    @Test
    fun `every declaration is imported under a name of its own in a fixed order`() {
        val source = catalogSource(listOf(keyword, button, root), null, "kit", emptyList())

        assertEquals(source, catalogSource(listOf(root, keyword, button), null, "kit", emptyList()))
        assertContains(source, "import `loose` as item0\n")
        assertContains(source, "import `stories`.`element`.`button` as item1\n")
        assertContains(source, "import `stories`.`object`.`fun` as item2\n")
        assertContains(source, "            item0,\n            item1,\n            item2,\n")
        assertFalse("controls =" in source)
    }

    @Test
    fun `the controls the title and the categories reach the main`() {
        val source = catalogSource(listOf(button), Declaration("stories.support", "look"), "a \"kit\" \$1", listOf("Showcase", "Form"))

        assertContains(source, "import `stories`.`support`.`look` as surroundings\n")
        assertContains(source, "    controls = surroundings,\n")
        assertContains(source, """title = "a \"kit\" \$1",""")
        assertContains(source, """listOf<String>("Showcase", "Form"),""")
    }

    @Test
    fun `an atlas without declarations still compiles`() {
        val source = catalogSource(emptyList(), null, "empty", emptyList())

        assertTrue("listOf<CatalogItem>(\n        )," in source, source)
        assertContains(source, "listOf<String>(),")
    }
}
