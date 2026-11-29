package dev.knshell.atlas.runner

import dev.knshell.atlas.core.CatalogItem
import dev.knshell.atlas.core.StoryGroup
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogOrderTest {

    private fun item(title: String, category: String?): CatalogItem = StoryGroup(title, emptyList(), emptyList(), category)

    private fun order(vararg items: CatalogItem, categories: List<String> = emptyList()): List<String> =
        orderedCatalog(items.toList(), categories).map { "${it.category ?: "-"}/${it.title}" }

    @Test
    fun `categories and titles go by name and what has no category comes first`() {
        assertEquals(
            listOf("-/Zed", "Element/Avatar", "Element/button", "Form/Input"),
            order(item("Input", "Form"), item("button", "Element"), item("Zed", null), item("Avatar", "Element")),
        )
    }

    @Test
    fun `the categories asked for come first in their order`() {
        assertEquals(
            listOf("Showcase/A", "Overlays/B", "Element/C", "Form/D"),
            order(
                item("D", "Form"),
                item("C", "Element"),
                item("B", "Overlays"),
                item("A", "Showcase"),
                categories = listOf("showcase", "Overlays", "Missing"),
            ),
        )
    }

    @Test
    fun `Ukrainian titles go by the alphabet and after Latin ones`() {
        assertEquals(
            listOf("-/UI", "-/Ґава", "-/Двір", "-/Єнот", "-/Жук", "-/Игрек", "-/Індик", "-/Їжак", "-/Йод"),
            order(
                *listOf("Йод", "Індик", "UI", "Жук", "Їжак", "Двір", "Ґава", "Игрек", "Єнот")
                    .map { item(it, null) }.toTypedArray(),
            ),
        )
    }

    @Test
    fun `an item declared under two names is listed once`() {
        val same = item("A", null)

        assertEquals(listOf("-/A"), order(same, same))
    }
}
