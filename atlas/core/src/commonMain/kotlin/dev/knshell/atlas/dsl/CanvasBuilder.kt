package dev.knshell.atlas.dsl

import androidx.compose.runtime.Composable
import dev.knshell.atlas.core.CanvasBlock
import dev.knshell.atlas.core.CanvasContent
import dev.knshell.atlas.core.CanvasSection
import dev.knshell.atlas.core.StoryCanvas
import dev.knshell.atlas.core.StoryGroup

/** The width of a block that does not name one. */
const val DEFAULT_BLOCK_WIDTH = 360

/** The width of a row of blocks unless a canvas names another. */
const val DEFAULT_ROW_WIDTH = 1200

/**
 * A canvas, listed in the tree beside the groups. Its blocks are laid out in the order they are
 * declared: left to right while they fit [rowWidth], then in the next row.
 *
 * ```kotlin
 * val showcase = canvas("UI kit", category = "Showcase") {
 *     section("Buttons") {
 *         block("Actions") { UButton("Save", onClick = {}) }
 *         include(buttonStories, "Variants", width = 760)
 *     }
 * }
 * ```
 */
fun canvas(
    title: String,
    category: String? = null,
    rowWidth: Int = DEFAULT_ROW_WIDTH,
    build: CanvasBuilder.() -> Unit,
): StoryCanvas {
    require(rowWidth > 0) { "[$title] the row width must be positive" }
    return CanvasBuilder(title).apply(build).build(category, rowWidth)
}

/** What a canvas and its sections share: declaring blocks. */
@AtlasDsl
abstract class BlockBuilder internal constructor(protected val canvasTitle: String) {
    internal abstract fun add(block: CanvasBlock)

    /** A block with content of its own, [width] pixels wide. */
    fun block(title: String, width: Int = DEFAULT_BLOCK_WIDTH, content: @Composable () -> Unit) =
        place(title, width, CanvasContent.Own(content))

    /** The entry [name] of [group] as a block, titled `Group / Entry` unless [title] says otherwise. */
    fun include(group: StoryGroup, name: String, width: Int = DEFAULT_BLOCK_WIDTH, title: String? = null) {
        val entry = requireNotNull(group.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }) {
            "[$canvasTitle] \"${group.title}\" has no entry \"$name\"; it has: ${group.entries.joinToString { it.name }}"
        }
        place(title ?: "${group.title} / ${entry.name}", width, CanvasContent.Included(group, entry))
    }

    private fun place(title: String, width: Int, content: CanvasContent) {
        require(width > 0) { "[$canvasTitle] block \"$title\" must be wider than 0" }
        add(CanvasBlock(title, width, content))
    }
}

class CanvasBuilder internal constructor(title: String) : BlockBuilder(title) {
    private val sections = mutableListOf<CanvasSection>()

    /** Blocks declared outside a section since the last one. */
    private var loose = mutableListOf<CanvasBlock>()

    override fun add(block: CanvasBlock) {
        loose += block
    }

    /** Blocks under a heading, starting in a row of their own. */
    fun section(title: String, build: SectionBuilder.() -> Unit) {
        closeLoose()
        sections += CanvasSection(title, SectionBuilder(canvasTitle).apply(build).blocks)
    }

    private fun closeLoose() {
        if (loose.isEmpty()) return
        sections += CanvasSection(null, loose)
        loose = mutableListOf()
    }

    internal fun build(category: String?, rowWidth: Int): StoryCanvas {
        closeLoose()
        val canvas = StoryCanvas(canvasTitle, category, sections.toList(), rowWidth)
        canvas.blocks.groupBy { it.title.lowercase() }.values.firstOrNull { it.size > 1 }?.let { same ->
            throw IllegalArgumentException("[$canvasTitle] two blocks are titled \"${same.first().title}\"")
        }
        return canvas
    }
}

class SectionBuilder internal constructor(title: String) : BlockBuilder(title) {
    internal val blocks = mutableListOf<CanvasBlock>()

    override fun add(block: CanvasBlock) {
        blocks += block
    }
}
