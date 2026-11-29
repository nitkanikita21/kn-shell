// ---------------------------------------------------------------------------
// A canvas: one large surface with blocks of whatever a catalog wants to show side by side, such as
// examples, whole screens, mockups and stories of its groups. It is looked at and used, not checked:
// golden runs know nothing of canvases.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.core

import androidx.compose.runtime.Composable
import dev.knshell.atlas.core.entry.StoryEntry

class StoryCanvas(
    override val title: String,
    override val category: String? = null,
    val sections: List<CanvasSection>,
    /** The width a row of blocks fills before the next row starts, in pixels. */
    val rowWidth: Int,
) : CatalogItem {
    val blocks: List<CanvasBlock> get() = sections.flatMap { it.blocks }
}

/** Blocks under a heading; [title] is `null` for blocks declared outside any section. */
class CanvasSection(val title: String?, val blocks: List<CanvasBlock>)

class CanvasBlock(
    /** Unique within its canvas. */
    val title: String,
    val width: Int,
    val content: CanvasContent,
)

sealed interface CanvasContent {
    /** Written for the canvas. */
    class Own(val render: @Composable () -> Unit) : CanvasContent

    /** An entry of a group, shown with the default args of the group. */
    class Included(val group: StoryGroup, val entry: StoryEntry) : CanvasContent
}

/**
 * [blocks] in rows, in their order: a row takes blocks while their widths and the [gap]s between
 * them fit [width]. A block wider than that has a row to itself.
 */
fun canvasRows(blocks: List<CanvasBlock>, width: Int, gap: Int): List<List<CanvasBlock>> {
    val rows = mutableListOf<MutableList<CanvasBlock>>()
    var used = 0
    blocks.forEach { block ->
        val row = rows.lastOrNull()
        if (row != null && used + gap + block.width <= width) {
            row += block
            used += gap + block.width
        } else {
            rows += mutableListOf(block)
            used = block.width
        }
    }
    return rows
}
