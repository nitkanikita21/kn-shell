package dev.knshell.atlas.core

/** What the tree of the atlas lists: a group of stories, or a canvas. */
sealed interface CatalogItem {
    val title: String

    /** The heading the sidebar lists the item under; `null` for none. */
    val category: String?
}
