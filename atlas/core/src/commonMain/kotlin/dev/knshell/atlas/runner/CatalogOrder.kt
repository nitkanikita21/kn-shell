// ---------------------------------------------------------------------------
// The order of a catalog nobody lists by hand: headings as asked for or by name, and under each the
// titles by name.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner

import dev.knshell.atlas.core.CatalogItem

/** The letters of the Ukrainian alphabet in their order, which the order of their codes is not. */
private const val UKRAINIAN = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя"

/** [text] as it is compared: case aside, Latin before Cyrillic, Ukrainian letters in alphabet order. */
private fun sortKey(text: String): String = buildString {
    text.lowercase().forEach {
        val at = UKRAINIAN.indexOf(it)
        append(if (at < 0) it else 'а' + at)
    }
}

/**
 * [items] in the order of the sidebar: those without a category first, then the categories named
 * in [categories] in that order, then the others by name; within each, by title. An item listed
 * under two names is taken once.
 */
fun orderedCatalog(items: List<CatalogItem>, categories: List<String> = emptyList()): List<CatalogItem> {
    val named = categories.map { it.lowercase() }
    return items.distinct().sortedWith(
        compareBy<CatalogItem>(
            { it.category != null },
            { item -> named.indexOf(item.category?.lowercase()).takeIf { it >= 0 } ?: named.size },
            { sortKey(it.category.orEmpty()) },
            { sortKey(it.title) },
        ),
    )
}
