package dev.knshell.atlas.core

import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.ArgItem
import dev.knshell.atlas.core.entry.StoryEntry

class StoryGroup(
    override val title: String,
    val args: List<Arg<*>>,
    val entries: List<StoryEntry>,
    /** The heading the sidebar lists the group under; `null` for none. Not part of story names. */
    override val category: String? = null,
    /** What the component is for, shown beside its stories. */
    val docs: String? = null,
    /** The panel of the args: the controls with their headings and paragraphs, after [docs]. */
    val layout: List<ArgItem> = args.map { ArgItem.Control(it) },
) : CatalogItem