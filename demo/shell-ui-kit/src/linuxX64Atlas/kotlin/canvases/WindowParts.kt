// ---------------------------------------------------------------------------
// The parts the example windows of a shell share: the frame of a window, a group of settings, one
// setting in it, and a row that can be picked. All of it is the kit's components and tokens.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import dev.knshell.compose.Align
import dev.knshell.compose.Box
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.Tristate
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.weight
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.theme.UTheme

/** Secondary text: what explains the line above it. */
@Composable
fun muted(size: Int = 12): Modifier = Modifier.uTextColor(UTheme.tokens.colors.mutedForeground).uFont(size)

/** A window of the shell: its title with an icon, buttons beside it and the content under them. */
@Composable
fun ShellWindow(
    title: String,
    icon: IconRef,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val tokens = UTheme.tokens
    UCard(
        accessibleLabel = title,
        modifier = Modifier.hExpand(),
        header = {
            Row(spacing = 8, modifier = Modifier.hExpand()) {
                Icon(icon, modifier = Modifier.align(v = Align.Center), size = 18, color = tokens.colors.foreground)
                Label(title, modifier = Modifier.uFont(15).extraBold().align(v = Align.Center))
                Box(Modifier.weight())
                actions()
            }
        },
        content = content,
    )
}

/** Settings that belong together, under one heading and separated by hairlines. */
@Composable
fun SettingGroup(title: String, rows: List<@Composable () -> Unit>) {
    Column(spacing = 6, modifier = Modifier.hExpand()) {
        Label(title, align = 0f, modifier = muted().extraBold())
        UCard(accessibleLabel = title, modifier = Modifier.hExpand()) {
            Column(spacing = 8, modifier = Modifier.hExpand()) {
                rows.forEachIndexed { index, row ->
                    if (index > 0) USeparator()
                    row()
                }
            }
        }
    }
}

/** One setting: what it is on the left, the control that changes it on the right. */
@Composable
fun SettingRow(title: String, description: String? = null, control: @Composable () -> Unit) {
    Row(spacing = 16, modifier = Modifier.hExpand().padding(horizontal = 0, vertical = 2)) {
        Column(spacing = 2, modifier = Modifier.hExpand().align(v = Align.Center)) {
            Label(title, align = 0f)
            description?.let { Label(it, align = 0f, wrap = true, modifier = muted()) }
        }
        Row(spacing = 8, modifier = Modifier.align(h = Align.End, v = Align.Center)) { control() }
    }
}

/**
 * A row of a list that is picked by pressing it: an icon, a name with an optional second line and
 * something short at the end. [width] is that of the row inside the button, whose content is
 * otherwise centred.
 */
@Composable
fun PickRow(
    title: String,
    icon: IconRef,
    width: Int,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: String? = null,
    picked: Boolean = false,
    disabled: Boolean = false,
) {
    val variant = if (picked) UVariant.Soft else UVariant.Ghost
    val color = if (picked) UColor.Primary else UColor.Neutral
    val foreground = UTheme.tokens.colors.variantStyle(color, variant).foreground
    UButton(
        onClick = onClick,
        color = color,
        variant = variant,
        disabled = disabled,
        accessibleLabel = listOfNotNull(title, subtitle, trailing).joinToString(", "),
        modifier = Modifier
            .align(h = Align.Fill)
            .padding(horizontal = 10, vertical = 4)
            .semantics(Semantics(pressed = if (picked) Tristate.True else Tristate.False)),
    ) {
        Row(spacing = 10, modifier = Modifier.width(width)) {
            Icon(icon, modifier = Modifier.align(v = Align.Center), size = 16, color = foreground)
            Column(spacing = 1, modifier = Modifier.hExpand().align(v = Align.Center)) {
                Label(title, align = 0f, ellipsize = true)
                subtitle?.let { Label(it, align = 0f, ellipsize = true, modifier = Modifier.uFont(11)) }
            }
            trailing?.let { Label(it, modifier = Modifier.uFont(11).align(v = Align.Center)) }
        }
    }
}
