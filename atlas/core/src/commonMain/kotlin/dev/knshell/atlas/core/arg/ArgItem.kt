// ---------------------------------------------------------------------------
// What a panel of args lists, in the order of the declaration: controls, headings and paragraphs.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.core.arg

sealed interface ArgItem {
    data class Control(val arg: Arg<*>) : ArgItem

    /** A heading over the controls that follow, with what they have in common. */
    data class Section(val title: String, val docs: String? = null) : ArgItem

    /** A paragraph of explanation where it was declared. */
    data class Docs(val text: String) : ArgItem
}

/**
 * These without the controls of [hidden]. A section that loses all its controls goes too, with its
 * paragraphs; one that never had any stays.
 */
fun List<ArgItem>.without(hidden: Collection<Arg<*>>): List<ArgItem> {
    if (hidden.isEmpty()) return this
    // Each section with what belongs to it; the first part is what comes before any section.
    val parts = mutableListOf(mutableListOf<ArgItem>())
    forEach { item ->
        if (item is ArgItem.Section) parts += mutableListOf<ArgItem>()
        parts.last() += item
    }
    fun ArgItem.isHidden() = this is ArgItem.Control && arg in hidden
    return parts.flatMap { part ->
        val emptied = part.firstOrNull() is ArgItem.Section &&
            part.any { it is ArgItem.Control } &&
            part.filterIsInstance<ArgItem.Control>().all { it.isHidden() }
        if (emptied) emptyList() else part.filterNot { it.isHidden() }
    }
}
