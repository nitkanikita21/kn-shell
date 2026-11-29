// ---------------------------------------------------------------------------
// A canvas on screen: its blocks in sections and rows on a surface that is dragged and zoomed. The
// blocks are live, each in the environment of the preview.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import dev.knshell.compose.vExpand
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import dev.knshell.atlas.core.CanvasBlock
import dev.knshell.atlas.core.CanvasContent
import dev.knshell.atlas.core.StoryCanvas
import dev.knshell.atlas.core.arg.ArgValues
import dev.knshell.atlas.core.arg.CellArgs
import dev.knshell.atlas.core.arg.LiveArgs
import dev.knshell.atlas.core.canvasRows
import dev.knshell.atlas.core.entry.Variants
import dev.knshell.atlas.core.entry.groups
import dev.knshell.atlas.core.entry.table
import dev.knshell.atlas.runner.AtlasHostService
import dev.knshell.atlas.runner.CanvasBackground
import dev.knshell.compose.Align
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Box
import dev.knshell.compose.Column
import dev.knshell.compose.Flow
import dev.knshell.compose.Grid
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.PanZoom
import dev.knshell.compose.PanZoomBackground
import dev.knshell.compose.PanZoomState
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.background
import dev.knshell.compose.extraBold
import dev.knshell.compose.fillAll
import dev.knshell.compose.fontSize
import dev.knshell.compose.hExpand
import dev.knshell.compose.maxWidth
import dev.knshell.compose.padding
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor
import dev.knshell.compose.weight
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import kotlin.math.roundToInt

/** Between blocks of a row, between rows, and between sections. */
private const val BLOCK_GAP = 24
private const val SECTION_GAP = 40
private const val SECTION_FONT = 18
private const val HINT_CHARS = 48

/** The strongest fleck of the paper grain. */
private const val GRAIN_ALPHA = 0.09f

/** One step of the zoom buttons. */
internal const val ZOOM_STEP = 1.25f

@Composable
internal fun CanvasView(service: AtlasHostService, canvas: StoryCanvas, modifier: Modifier) {
    val state = service.canvasView(canvas)
    Column(modifier = modifier.testTag("canvas")) {
        CanvasBar(service, canvas, state)
        Row(modifier = Modifier.weight().fillAll()) {
            key(canvas) {
                PanZoom(
                    state,
                    Modifier.weight().fillAll().background(AtlasTheme.stage, transitionMs = 0).testTag("canvas:view"),
                    background = service.view.canvasBackground.paint(),
                ) {
                    Column(spacing = SECTION_GAP, modifier = Modifier.align(h = Align.Start, v = Align.Start)) {
                        canvas.sections.forEachIndexed { index, section ->
                            key(index) {
                                Column(spacing = 14, modifier = Modifier.align(h = Align.Start)) {
                                    section.title?.let { title ->
                                        Label(
                                            title,
                                            align = 0f,
                                            modifier = chrome(AtlasTheme.dim).fontSize(SECTION_FONT).extraBold(),
                                        )
                                    }
                                    Column(spacing = BLOCK_GAP, modifier = Modifier.align(h = Align.Start)) {
                                        canvasRows(section.blocks, canvas.rowWidth, BLOCK_GAP).forEach { row ->
                                            key(row.first().title) {
                                                Row(spacing = BLOCK_GAP, modifier = Modifier.align(h = Align.Start)) {
                                                    row.forEach { block -> key(block.title) { Block(service, block) } }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // The controls act on the blocks too, so a canvas has their half of the panel.
            if (service.controls != null && !service.view.argsHidden) {
                ArgsPanel(service, story = null, modifier = Modifier.width(PANEL_WIDTH).vExpand())
            }
        }
    }
}

@Composable
private fun CanvasBar(service: AtlasHostService, canvas: StoryCanvas, state: PanZoomState) {
    val view = service.view
    Row(
        spacing = 8,
        modifier = with(AtlasTheme) {
            Modifier.hExpand().background(panel, transitionMs = 0).hairline(setOf(BorderSide.Bottom))
                .padding(horizontal = 8, vertical = 4)
        },
    ) {
        ToolButton(
            "",
            "view:sidebar",
            icon = Lucide.PanelLeft,
            color = if (view.sidebarHidden) AtlasTheme.accent else AtlasTheme.dim,
        ) { view.sidebarHidden = !view.sidebarHidden }
        Icon(Lucide.LayoutDashboard, Modifier.align(v = Align.Center), size = 14, color = AtlasTheme.accent)
        Label(canvas.title, modifier = chrome(AtlasTheme.fg).extraBold().align(v = Align.Center))
        // In a narrow window the count gives way to the buttons, as the hint does.
        Label(
            "блоків: ${canvas.blocks.size}",
            ellipsize = true,
            modifier = chrome(AtlasTheme.dim).align(v = Align.Center).testTag("canvas:count"),
        )
        // The hint takes the room that is left, and is cut first when there is little.
        Label(
            "тло чи два пальці — рух · щипок — масштаб",
            align = 1f,
            maxWidthChars = HINT_CHARS,
            ellipsize = true,
            modifier = chrome(AtlasTheme.dim).weight().align(v = Align.Center),
        )
        // One button that goes round the backgrounds; its icon shows the one on screen.
        ToolButton("", "canvas:background", icon = view.canvasBackground.icon(), color = AtlasTheme.dim) {
            val all = CanvasBackground.entries
            view.canvasBackground = all[(view.canvasBackground.ordinal + 1) % all.size]
        }
        ToolButton("−", "canvas:zoom:out", color = AtlasTheme.dim) { state.zoomBy(1 / ZOOM_STEP) }
        ToolButton("${(state.scale * 100).roundToInt()}%", "canvas:zoom:reset") { state.zoomTo(1f) }
        ToolButton("+", "canvas:zoom:in", color = AtlasTheme.dim) { state.zoomBy(ZOOM_STEP) }
        ToolButton("вмістити все", "canvas:zoom:fit", color = AtlasTheme.dim) { state.fit() }
        if (service.controls != null) {
            ToolButton(
                "",
                "view:args",
                icon = Lucide.PanelRight,
                color = if (view.argsHidden) AtlasTheme.accent else AtlasTheme.dim,
            ) { view.argsHidden = !view.argsHidden }
        }
    }
}

private fun CanvasBackground.paint(): PanZoomBackground = when (this) {
    CanvasBackground.Dots -> PanZoomBackground.Dots(AtlasTheme.line2)
    CanvasBackground.Paper -> PanZoomBackground.Grain(AtlasTheme.fg.copy(alpha = GRAIN_ALPHA))
    CanvasBackground.Plain -> PanZoomBackground.None
}

private fun CanvasBackground.icon(): IconRef = when (this) {
    CanvasBackground.Dots -> Lucide.Grip
    CanvasBackground.Paper -> Lucide.StickyNote
    CanvasBackground.Plain -> Lucide.Square
}

@Composable
private fun Block(service: AtlasHostService, block: CanvasBlock) {
    val content = block.content
    // A table takes the width its cells need; everything else wraps at the width of the block.
    val table = content is CanvasContent.Included && (content.entry as? Variants)?.axisArgs?.size == 2
    val sized = if (table) Modifier.width(block.width) else Modifier.width(block.width).maxWidth(block.width)
    Column(
        modifier = with(AtlasTheme) {
            sized.align(h = Align.Start, v = Align.Start).hairline().testTag("canvas:block:${block.title}")
        },
    ) {
        Row(
            spacing = 8,
            modifier = with(AtlasTheme) {
                Modifier.hExpand().background(panel, transitionMs = 0).hairline(setOf(BorderSide.Bottom))
                    .padding(horizontal = 10, vertical = 4)
            },
        ) {
            Label(block.title, align = 0f, modifier = chrome(AtlasTheme.fg).weight().align(v = Align.Center))
            if (content is CanvasContent.Included) {
                ToolButton("відкрити", "canvas:open:${block.title}", color = AtlasTheme.dim) {
                    service.select(content.group, content.entry)
                }
            }
        }
        Decorated(LocalSurroundings.current, Modifier.hExpand()) {
            when (content) {
                is CanvasContent.Own -> content.render()
                is CanvasContent.Included -> {
                    val args = remember(content) { LiveArgs(content.group.args) }
                    when (val entry = content.entry) {
                        is Variants -> CanvasMatrix(entry, args)
                        else -> entry.render(args)
                    }
                }
            }
        }
    }
}

/** A matrix without the tools of its own page: a table for two axes, else captioned previews. */
@Composable
private fun CanvasMatrix(variants: Variants, args: ArgValues) {
    if (variants.axisArgs.size == 2) {
        val table = remember(variants) { variants.table() }
        Grid(columns = table.columns.size + 1, spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            Box()
            table.columns.forEach { column -> Label(column, modifier = chrome(AtlasTheme.dim)) }
            table.rows.forEachIndexed { index, row ->
                Label(row, align = 1f, modifier = chrome(AtlasTheme.dim).align(v = Align.Center))
                table.cells[index].forEach { combo ->
                    if (combo == null) {
                        Label("—", modifier = chrome(AtlasTheme.dim))
                    } else {
                        key(combo) { variants.render(remember(combo, args) { CellArgs(combo, args) }) }
                    }
                }
            }
        }
        return
    }
    val groups = remember(variants) { variants.groups() }
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        groups.forEach { group ->
            key(group.title) {
                Flow(spacing = 12, modifier = Modifier.hExpand()) {
                    group.combos.forEach { combo ->
                        key(combo) {
                            Column(spacing = 4, modifier = Modifier.align(h = Align.Start, v = Align.Start)) {
                                Label(captionFor(variants, combo), align = 0f, modifier = chrome(AtlasTheme.dim))
                                variants.render(remember(combo, args) { CellArgs(combo, args) })
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun chrome(color: dev.knshell.compose.Color): Modifier =
    with(AtlasTheme) { Modifier.themedText().textColor(color, transitionMs = 0) }
