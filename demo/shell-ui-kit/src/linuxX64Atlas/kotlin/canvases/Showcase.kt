// ---------------------------------------------------------------------------
// The canvases of the kit's catalog: the whole kit on one surface, and a mockup of a shell.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.canvas
import dev.knshell.compose.Align
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.hExpand
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UAvatar
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UKbd
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.feedback.UAlert
import dev.knshell.uikit.components.feedback.UProgress
import dev.knshell.uikit.components.feedback.USkeleton
import dev.knshell.uikit.components.form.UCheckbox
import dev.knshell.uikit.components.form.UChecked
import dev.knshell.uikit.components.form.UFormField
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.components.form.URadioGroup
import dev.knshell.uikit.components.form.URadioItem
import dev.knshell.uikit.components.form.USelect
import dev.knshell.uikit.components.form.USlider
import dev.knshell.uikit.components.form.USwitch
import dev.knshell.uikit.components.navigation.UTabItem
import dev.knshell.uikit.components.navigation.UTabs
import dev.knshell.uikit.components.overlays.UDropdownMenu
import dev.knshell.uikit.components.overlays.UMenuItem
import dev.knshell.uikit.components.overlays.UModal
import dev.knshell.uikit.components.overlays.UPopover
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.element.uButtonStories
import stories.support.OverlayStage

val kitShowcase = canvas("UI kit", category = "Showcase") {
    section("Buttons and marks") {
        block("Actions", width = 480) { Actions() }
        block("Marks", width = 360) { Marks() }
        include(uButtonStories, "Variants", width = 760)
        include(uButtonStories, "States", width = 416)
    }
    section("Form") {
        block("Fields", width = 380) { Fields() }
        block("Choices", width = 320) { Choices() }
        block("Messages", width = 452) { Messages() }
    }
    section("Navigation and layers") {
        block("Tabs", width = 480) { Sections() }
        block("Menu, popover and dialog", width = 520) { Floating() }
    }
    section("Screens") {
        block("Network settings", width = 420) { NetworkScreen() }
        block("Bar and notifications", width = 640) { ShellScreen() }
    }
}

val shellMockup = canvas("Shell mockup", category = "Showcase", rowWidth = 1100) {
    block("Bar", width = 640) { ShellBar() }
    block("Notifications", width = 400) { Notifications() }
    block("Network settings", width = 420) { NetworkScreen() }
}

@Composable
private fun Actions() {
    var presses by remember { mutableStateOf(0) }
    Column(spacing = 12) {
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UButton("Save", onClick = { presses++ }, leadingIcon = Lucide.Check)
            UButton("Cancel", onClick = { presses = 0 }, variant = UVariant.Outline)
            UButton("Delete", onClick = {}, color = UColor.Error)
        }
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UButton("Next", onClick = { presses++ }, variant = UVariant.Soft, trailingIcon = Lucide.ArrowRight)
            UButton("Saving", onClick = {}, loading = true)
            UButton("Unavailable", onClick = {}, disabled = true)
        }
        Label("Pressed: $presses", align = 0f)
    }
}

@Composable
private fun Marks() {
    Column(spacing = 12) {
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UBadge("New")
            UBadge("Attention", color = UColor.Warning)
            UBadge("12", color = UColor.Error, variant = UVariant.Solid)
            UBadge("Draft", color = UColor.Neutral, variant = UVariant.Outline)
        }
        USeparator(label = "keys")
        UKbd(listOf("Ctrl", "K"), modifier = Modifier.align(h = Align.Start))
        USeparator(label = "people")
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UAvatar("Anna Boyko")
            UAvatar("Oleh Petrenko")
            UAvatar("Terminal", icon = Lucide.Terminal)
        }
    }
}

@Composable
private fun Fields() {
    var host by remember { mutableStateOf("workstation") }
    var volume by remember { mutableStateOf(60f) }
    var font by remember { mutableStateOf<String?>("Adwaita Sans") }
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        UFormField(
            "Host name",
            description = "Latin letters only.",
            error = "The name cannot be empty.".takeIf { host.isBlank() },
        ) {
            UInput(host, { host = it })
        }
        UFormField("Font") {
            USelect(listOf("Adwaita Sans", "JetBrains Mono", "Inter"), font, { font = it }, label = { it })
        }
        USlider(volume, { volume = it }, accessibleLabel = "Volume")
        Label("Volume: ${volume.toInt()}", align = 0f)
    }
}

@Composable
private fun Choices() {
    var all by remember { mutableStateOf(true) }
    var bluetooth by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf("top") }
    Column(spacing = 12) {
        UCheckbox(if (all) UChecked.On else UChecked.Off, { all = it }, label = "All notifications")
        UCheckbox(UChecked.Mixed, {}, label = "Partly")
        USwitch(bluetooth, { bluetooth = it }, label = "Bluetooth")
        URadioGroup(
            listOf(URadioItem("top", "Top"), URadioItem("bottom", "Bottom")),
            position,
            { position = it },
            legend = "Bar",
        )
    }
}

@Composable
private fun Messages() {
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        UAlert("Low on space", description = "2 GB left.", color = UColor.Warning)
        UAlert("Updated", color = UColor.Success, onClose = {})
        UProgress(0.62f, accessibleLabel = "Copying")
        USkeleton(width = 260)
        USkeleton(width = 180)
    }
}

@Composable
private fun Sections() {
    var tab by remember { mutableStateOf("general") }
    UTabs(
        listOf(
            UTabItem("general", "General"),
            UTabItem("sound", "Sound"),
            UTabItem("network", "Network", disabled = true),
            UTabItem("about", "About"),
        ),
        tab,
        { tab = it },
        accessibleLabel = "Settings",
    ) { item -> Label("Section “${item.label}”", align = 0f) }
}

@Composable
private fun Floating() {
    var chosen by remember { mutableStateOf("nothing") }
    var popover by remember { mutableStateOf(false) }
    var modal by remember { mutableStateOf(false) }
    // The dialog covers the block, so the block takes its room up front.
    OverlayStage(width = 480, height = 260) {
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UDropdownMenu(
                listOf(
                    listOf(
                        UMenuItem("Edit", onSelect = { chosen = "edit" }, icon = Lucide.Pencil),
                        UMenuItem("Copy", onSelect = { chosen = "copy" }, icon = Lucide.Copy),
                    ),
                    listOf(UMenuItem("Log out", onSelect = { chosen = "log out" }, color = UColor.Error)),
                ),
            ) { trigger ->
                UButton("Menu", onClick = trigger.onClick, modifier = trigger.modifier, variant = UVariant.Outline)
            }
            UPopover(
                popover,
                { popover = it },
                accessibleLabel = "Volume",
                content = { Label("Anything can go here.") },
            ) { trigger ->
                UButton("Popover", onClick = trigger.onClick, modifier = trigger.modifier, variant = UVariant.Outline)
            }
            UTooltip("Copy", kbds = listOf("Ctrl", "C")) { trigger ->
                UButton(
                    onClick = trigger.onClick,
                    modifier = trigger.modifier,
                    variant = UVariant.Soft,
                    leadingIcon = Lucide.Copy,
                    accessibleLabel = "Copy",
                )
            }
            UButton("Dialog", onClick = { modal = true })
        }
        Label("Chosen: $chosen", align = 0f)
        UModal(
            modal,
            { modal = it },
            title = "Delete the workspace?",
            description = "Its windows move to the first one.",
            footer = {
                UButton("Cancel", onClick = { modal = false }, variant = UVariant.Outline)
                UButton("Delete", onClick = { modal = false }, color = UColor.Error)
            },
        )
    }
}
