package dev.knshell.app.feature.workspaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import dev.knshell.animation.AnimationSpec
import dev.knshell.animation.Easing
import dev.knshell.app.ui.effectFill
import dev.knshell.compose.Align
import dev.knshell.compose.Box
import dev.knshell.compose.Color
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.animatedHeight
import dev.knshell.compose.animatedWidth
import dev.knshell.compose.extraBold
import dev.knshell.compose.height
import dev.knshell.compose.onClick
import dev.knshell.compose.padding
import dev.knshell.compose.pointerCursor
import dev.knshell.compose.semantics
import dev.knshell.compose.weight
import dev.knshell.services.WorkspacesService
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UTheme

/**
 * The workspaces of the compositor, drawn as [WorkspacesParams.style] says: tabs with their text, dots,
 * or dots with the active one widened into a pill with its text. The bar takes no keyboard, so they are
 * clicked; a screen reader still learns which one is selected.
 */
@Composable
fun Workspaces(service: WorkspacesService, params: WorkspacesParams = WorkspacesParams()) {
    val workspaces by service.state.collectAsState()
    val dotted = params.style != WorkspaceStyle.Tabs
    Row(
        spacing = if (dotted) DOT_GAP else 0,
        modifier = Modifier
            // Its own height, centred, also in an island that a taller widget makes taller.
            .align(v = Align.Center)
            .uFill(
                UTheme.tokens.colors.card,
                border = UTheme.tokens.colors.border.takeIf { params.border },
                radius = UTheme.tokens.radius.md,
            )
            .padding(horizontal = if (dotted) DOT_GAP else 0)
            .semantics(Semantics(role = Role.TabList, label = "Робочі простори")),
    ) {
        for (tab in workspaceTabs(workspaces, params)) {
            key(tab.workspace.name) {
                val select = Modifier.selects(tab) { service.focus(tab.workspace.name) }
                if (dotted) DotItem(tab, params, select) else TabItem(tab, params, select)
            }
        }
    }
}

/** A tab with the workspace's text; the active one is wider and filled. */
@Composable
private fun TabItem(tab: WorkspaceTab, params: WorkspacesParams, modifier: Modifier) {
    val active = tab.workspace.active
    val colors = UTheme.tokens.colors
    Box(
        Modifier
            .animatedWidth(target = if (active) params.activeWidth else params.width, spec = SIZE_SPEC)
            .then(
                if (active) {
                    Modifier.effectFill(params.activeEffect, colors.primary, params.accentColor(), UTheme.tokens.radius.md)
                } else {
                    Modifier.uFill(colors.primary.withAlpha(0f), radius = UTheme.tokens.radius.md)
                },
            )
            .uTextColor(if (active) colors.primaryForeground else tab.idleText())
            .then(modifier),
    ) {
        Label(params.text(tab.workspace), Modifier.bold(active).weight(1.0))
    }
}

/** A dot; the active one is a bar (`dots`) or a pill with its text (`pill`). */
@Composable
private fun DotItem(tab: WorkspaceTab, params: WorkspacesParams, modifier: Modifier) {
    val active = tab.workspace.active
    val shape = dotShape(active, params)
    // A row as tall as the pill around every dot, so a small dot is easier to hit. A Row, not a Box: a
    // Box is a vertical GtkBox, which puts its child at the top.
    val room = maxOf(PILL_HEIGHT, params.dotSize)
    Row(spacing = 0, modifier = Modifier.height(room).align(v = Align.Center).then(modifier)) {
        // An animated size follows the main axis only: this vertical Box animates the height and clips,
        // the Row inside it the width.
        Box(
            Modifier
                .animatedHeight(target = shape.height, spec = SIZE_SPEC)
                .align(v = Align.Center)
                .then(
                    if (active) {
                        Modifier.effectFill(params.activeEffect, UTheme.tokens.colors.primary, params.accentColor(), room / 2)
                    } else {
                        Modifier.uFill(tab.dotFill(shape), radius = room / 2)
                    },
                )
                .uTextColor(if (active) UTheme.tokens.colors.primaryForeground else tab.idleText()),
        ) {
            Row(spacing = 0, modifier = Modifier.animatedWidth(target = shape.width, crossSize = shape.height, spec = SIZE_SPEC)) {
                if (shape.text) {
                    Label(
                        params.text(tab.workspace),
                        Modifier.uFont(DOT_FONT).bold(active).align(v = Align.Center).weight(1.0),
                    )
                }
            }
        }
    }
}

/** The size of a dot, and whether it shows the workspace's text. */
internal data class DotShape(val width: Int, val height: Int, val text: Boolean)

internal fun dotShape(active: Boolean, params: WorkspacesParams): DotShape = when {
    active && params.style == WorkspaceStyle.Pill -> DotShape(params.activeWidth, PILL_HEIGHT, text = true)
    active -> DotShape(params.dotSize * 8 / 3, params.dotSize, text = false)
    params.dotText -> DotShape(PILL_HEIGHT, PILL_HEIGHT, text = true)
    else -> DotShape(params.dotSize, params.dotSize, text = false)
}

/** Clicks focus the workspace; a screen reader hears a tab, selected when active. */
private fun Modifier.selects(tab: WorkspaceTab, focus: () -> Unit): Modifier = this
    .pointerCursor()
    .onClick(focus)
    .semantics(Semantics(role = Role.Tab, label = "Простір ${tab.workspace.name}", selected = tab.workspace.active))

private fun Modifier.bold(on: Boolean): Modifier = if (on) extraBold() else this

/** The text of an inactive workspace; fainter for one kept by `persistent` that does not exist yet. */
@Composable
private fun WorkspaceTab.idleText(): Color {
    val muted = UTheme.tokens.colors.mutedForeground
    return if (exists) muted else muted.withAlpha(0.5f)
}

/** The fill of a dot: primary when active; none behind text, like an inactive tab; else quieter than text. */
@Composable
private fun WorkspaceTab.dotFill(shape: DotShape): Color {
    val colors = UTheme.tokens.colors
    return when {
        workspace.active -> colors.primary
        shape.text -> colors.primary.withAlpha(0f)
        else -> colors.mutedForeground.withAlpha(if (exists) 0.45f else 0.2f)
    }
}

/** The accent of the active effect, a colour of the theme. */
@Composable
private fun WorkspacesParams.accentColor(): Color = UTheme.tokens.colors.colorSet(accent.ui).fill

private val SIZE_SPEC = AnimationSpec.Tween(200, Easing.OutCubic)

/** The room around a dot, the height of the active pill, and the size of the text in dots. */
private const val DOT_GAP = 6
private const val PILL_HEIGHT = 18
private const val DOT_FONT = 11
