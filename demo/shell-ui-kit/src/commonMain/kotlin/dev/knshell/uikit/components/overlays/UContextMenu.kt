package dev.knshell.uikit.components.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.FocusRequester
import dev.knshell.compose.Key
import dev.knshell.compose.Modifier
import dev.knshell.compose.Semantics
import dev.knshell.compose.focusRequester
import dev.knshell.compose.onKey
import dev.knshell.compose.onSecondaryClick
import dev.knshell.compose.semantics
import dev.knshell.shell.Popup
import dev.knshell.uikit.core.UAlign
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.overlay.UPopupSurface
import dev.knshell.uikit.overlay.UTrigger
import dev.knshell.uikit.overlay.toPopupAlign
import dev.knshell.uikit.overlay.toPopupSide
import dev.knshell.uikit.theme.UTheme

/**
 * A menu of actions that opens at the content, as a context menu does. The secondary mouse button
 * on the content, or the Menu key and Shift+F10 while it has the focus, opens it, with the first
 * item focused. The keys inside the menu, and its submenus, are those of [UDropdownMenu].
 *
 * The content is given a [UTrigger] to apply to its focusable widget; its `onClick` does nothing,
 * because a context menu opens only from those gestures. Enter, Space or a click on an item run it and
 * close the menu; Escape or Tab closes it, and the focus goes back to the content.
 *
 * [accessibleLabel] names the menu for assistive technology and is required.
 */
@Composable
fun UContextMenu(
    items: List<List<UMenuItem>>,
    modifier: Modifier = Modifier,
    accessibleLabel: String,
    ui: UDropdownMenuUi = UDropdownMenuUi(),
    content: @Composable (UTrigger) -> Unit,
) {
    require(accessibleLabel.isNotBlank()) { "a UContextMenu needs an accessibleLabel" }
    val themed = uDropdownMenuDefaults().ui
    var open by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf(0) }
    val contentRequester = remember { FocusRequester() }

    fun show() {
        session++
        open = true
    }

    Popup(
        open = open,
        onDismiss = { open = false },
        modifier = modifier,
        side = USide.Bottom.toPopupSide(),
        align = UAlign.Start.toPopupAlign(),
        autoFocus = false,
        content = {
            UPopupSurface(modifier = themed.surface.then(ui.surface)) {
                UMenuList(
                    items = items,
                    ui = ui,
                    size = uDropdownMenuDefaults().size,
                    startAt = null,
                    session = session,
                    active = open,
                    label = accessibleLabel,
                    onActivate = { item ->
                        open = false
                        item.onSelect()
                    },
                    onTab = { backwards ->
                        open = false
                        contentRequester.moveFocus(backwards = backwards)
                    },
                )
            }
        },
    ) {
        content(
            UTrigger(
                modifier = Modifier
                    .focusRequester(contentRequester)
                    .semantics(Semantics(expanded = open, hasPopup = true))
                    .onKey { event ->
                        val menuKey = event.key == Key.Menu || (event.key == Key.F10 && event.shift)
                        if (menuKey) show()
                        menuKey
                    }
                    .onSecondaryClick { _, _ -> show() },
                onClick = {},
            ),
        )
    }
}
