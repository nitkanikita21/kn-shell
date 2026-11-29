package dev.knshell.uikit.components.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.knshell.compose.Align
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Box
import dev.knshell.compose.Color
import dev.knshell.compose.Column
import dev.knshell.compose.FocusScope
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Portal
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.SemanticsRef
import dev.knshell.compose.Stack
import dev.knshell.compose.align
import dev.knshell.compose.border
import dev.knshell.compose.expand
import dev.knshell.compose.hExpand
import dev.knshell.compose.height
import dev.knshell.compose.onClick
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.semanticsRef
import dev.knshell.compose.semiBold
import dev.knshell.compose.weight
import dev.knshell.compose.width
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** The edge of the window a [UDrawer] is attached to. */
enum class UDrawerSide { Left, Right, Bottom }

data class UDrawerUi(
    /** The dimmed layer behind the drawer. */
    val overlay: Modifier = Modifier,
    /** The drawer itself. */
    val panel: Modifier = Modifier,
    val header: Modifier = Modifier,
    val title: Modifier = Modifier,
    val description: Modifier = Modifier,
    val body: Modifier = Modifier,
    val footer: Modifier = Modifier,
)

data class UDrawerDefaults(
    /** The accessible name of the close button. */
    val closeLabel: String = "Close",
    val ui: UDrawerUi = UDrawerUi(),
) : UComponentDefaults

/** The drawer defaults of the current theme. */
@Composable
fun uDrawerDefaults(): UDrawerDefaults = UTheme.config.find() ?: UDrawerDefaults()

private val Scrim = Color(0, 0, 0, 0.5f)

/** Longest line of the description before it wraps. */
private const val TEXT_CHARS = 48

/**
 * A panel attached to one edge of the window, over a dimmed backdrop: [side] picks the edge and [size]
 * is its width, or its height for [UDrawerSide.Bottom]. It has the behaviour of [UModal]: in the
 * nearest `OverlayHost`, while [open] the keyboard stays inside it (Tab goes around its controls),
 * Escape and a click on the backdrop call [onOpenChange] with `false` when [dismissible], and closing
 * gives the focus back to where it was.
 *
 * The first control takes the focus. The close button is named by [uDrawerDefaults]' `closeLabel`.
 */
@Composable
fun UDrawer(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    side: UDrawerSide = UDrawerSide.Right,
    size: Int = 320,
    dismissible: Boolean = true,
    ui: UDrawerUi = UDrawerUi(),
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (!open) return
    Portal {
        val tokens = UTheme.tokens
        val defaults = uDrawerDefaults()
        val themed = defaults.ui
        val titleRef = remember { SemanticsRef() }
        val descriptionRef = remember { SemanticsRef() }
        val dismiss = { if (dismissible) onOpenChange(false) }
        val placement = when (side) {
            UDrawerSide.Left -> Modifier.align(h = Align.Start, v = Align.Fill).width(size)
            UDrawerSide.Right -> Modifier.align(h = Align.End, v = Align.Fill).width(size)
            UDrawerSide.Bottom -> Modifier.align(h = Align.Fill, v = Align.End).height(size)
        }

        Stack(modifier = Modifier.expand()) {
            // Beside the drawer, not around it: a click inside the drawer must not reach the backdrop.
            Box(
                Modifier.expand().uFill(Scrim).onClick { dismiss() }.then(themed.overlay).then(ui.overlay),
            )
            FocusScope(
                modifier = placement
                    .onKey { event ->
                        val escape = event.key == Key.Escape
                        if (escape) dismiss()
                        escape
                    },
                trap = true,
                autoFocus = true,
            ) {
                Column(
                    modifier = Modifier
                        .expand()
                        .uFill(tokens.colors.popover, border = tokens.colors.border, radius = tokens.radius.lg, shadow = true)
                        .uTextColor(tokens.colors.popoverForeground)
                        .uFont(size = 13)
                        .semantics(
                            Semantics(
                                role = Role.Dialog,
                                modal = true,
                                labelledBy = titleRef,
                                describedBy = descriptionRef.takeIf { description != null },
                            ),
                        )
                        .then(themed.panel)
                        .then(ui.panel)
                        .then(modifier),
                ) {
                    Row(
                        spacing = tokens.spacing.md,
                        modifier = Modifier
                            .hExpand()
                            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md)
                            .then(themed.header)
                            .then(ui.header),
                    ) {
                        Column(spacing = tokens.spacing.xs, modifier = Modifier.hExpand().align(v = Align.Center)) {
                            Label(
                                title,
                                align = 0f,
                                modifier = Modifier.semanticsRef(titleRef).uFont(size = 15).semiBold()
                                    .then(themed.title).then(ui.title),
                            )
                            if (description != null) {
                                Label(
                                    description,
                                    align = 0f,
                                    wrap = true,
                                    maxWidthChars = TEXT_CHARS,
                                    modifier = Modifier.semanticsRef(descriptionRef)
                                        .uTextColor(tokens.colors.mutedForeground)
                                        .then(themed.description).then(ui.description),
                                )
                            }
                        }
                        if (dismissible) {
                            UButton(
                                onClick = { dismiss() },
                                modifier = Modifier.align(v = Align.Start),
                                color = UColor.Neutral,
                                variant = UVariant.Ghost,
                                size = USize.Sm,
                                leadingIcon = Lucide.X,
                                accessibleLabel = defaults.closeLabel,
                            )
                        }
                    }
                    Column(
                        spacing = tokens.spacing.sm,
                        modifier = Modifier
                            .hExpand()
                            .weight()
                            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.xs)
                            .then(themed.body)
                            .then(ui.body),
                    ) { content() }
                    if (footer != null) {
                        Row(
                            spacing = tokens.spacing.sm,
                            modifier = Modifier
                                .hExpand()
                                .border(tokens.colors.border, sides = setOf(BorderSide.Top), transitionMs = tokens.motion.themeMs)
                                .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md)
                                .then(themed.footer)
                                .then(ui.footer),
                        ) {
                            Row(spacing = tokens.spacing.sm, modifier = Modifier.hExpand().align(h = Align.End)) {
                                footer()
                            }
                        }
                    }
                }
            }
        }
    }
}
