// ---------------------------------------------------------------------------
// The system window of a shell, as it drops from the bar: toggles for the radios and the
// microphone, the sliders, and the devices behind them. The data is made up.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UAvatar
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.form.USlider
import dev.knshell.uikit.components.navigation.UAccordion
import dev.knshell.uikit.components.navigation.UAccordionItem
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.theme.UTheme

private class Device(val name: String, val detail: String, val icon: IconRef)

private val networks = listOf(
    Device("home-5G", "5 GHz", Lucide.Wifi),
    Device("office", "secured", Lucide.Wifi),
    Device("guest", "open", Lucide.Wifi),
)

private val bluetoothDevices = listOf(
    Device("Headphones", "80% charged", Lucide.Headphones),
    Device("Mouse", "45% charged", Lucide.Mouse),
    Device("Phone", "not connected", Lucide.Smartphone),
)

private val outputs = listOf(
    Device("Headphones", "Bluetooth", Lucide.Headphones),
    Device("Speakers", "built-in", Lucide.Speaker),
    Device("HDMI monitor", "DisplayPort", Lucide.Monitor),
)

/** The quick settings of a shell, with the device list [expanded] open: `wifi`, `bluetooth`, `output`. */
@Composable
fun QuickSettings(expanded: String? = null) {
    var wifi by remember { mutableStateOf(true) }
    var bluetooth by remember { mutableStateOf(true) }
    var microphone by remember { mutableStateOf(true) }
    var quiet by remember { mutableStateOf(false) }
    var night by remember { mutableStateOf(false) }
    var flight by remember { mutableStateOf(false) }
    var sound by remember { mutableStateOf(true) }
    var volume by remember { mutableStateOf(65f) }
    var gain by remember { mutableStateOf(40f) }
    var brightness by remember { mutableStateOf(80f) }
    var network by remember { mutableStateOf("home-5G") }
    var connected by remember { mutableStateOf(setOf("Headphones", "Mouse")) }
    var output by remember { mutableStateOf("Headphones") }
    var open by remember { mutableStateOf(setOfNotNull(expanded)) }

    val wifiOn = wifi && !flight
    val bluetoothOn = bluetooth && !flight

    UCard(
        accessibleLabel = "Quick settings",
        modifier = Modifier.hExpand(),
        header = { UserLine() },
    ) {
        Column(spacing = 14, modifier = Modifier.hExpand()) {
            Column(spacing = 8, modifier = Modifier.hExpand()) {
                TileRow {
                    Tile("Wi-Fi", if (wifiOn) network else "off", Lucide.Wifi, wifiOn, flight) { wifi = it }
                    Tile(
                        "Bluetooth",
                        if (bluetoothOn) "devices: ${connected.size}" else "off",
                        if (bluetoothOn) Lucide.Bluetooth else Lucide.BluetoothOff,
                        bluetoothOn,
                        flight,
                    ) { bluetooth = it }
                }
                TileRow {
                    Tile(
                        "Microphone",
                        if (microphone) "on" else "off",
                        if (microphone) Lucide.Mic else Lucide.MicOff,
                        microphone,
                    ) { microphone = it }
                    Tile(
                        "Do not disturb",
                        if (quiet) "on" else "off",
                        if (quiet) Lucide.BellOff else Lucide.Bell,
                        quiet,
                    ) { quiet = it }
                }
                TileRow {
                    Tile("Night light", if (night) "3400 K" else "off", Lucide.Moon, night) { night = it }
                    Tile("Airplane mode", if (flight) "on" else "off", Lucide.Plane, flight) { flight = it }
                }
            }

            Column(spacing = 10, modifier = Modifier.hExpand()) {
                Level(
                    "Volume",
                    if (sound) Lucide.Volume2 else Lucide.VolumeX,
                    volume,
                    { volume = it; sound = true },
                    disabled = false,
                    muteLabel = if (sound) "Mute" else "Unmute",
                    onMute = { sound = !sound },
                    shown = if (sound) "${volume.toInt()}%" else "muted",
                )
                Level(
                    "Microphone",
                    if (microphone) Lucide.Mic else Lucide.MicOff,
                    gain,
                    { gain = it },
                    disabled = !microphone,
                    muteLabel = if (microphone) "Mute microphone" else "Unmute microphone",
                    onMute = { microphone = !microphone },
                    shown = if (microphone) "${gain.toInt()}%" else "off",
                )
                Level(
                    "Brightness",
                    Lucide.Sun,
                    brightness,
                    { brightness = it },
                    disabled = false,
                    muteLabel = "Full brightness",
                    onMute = { brightness = 100f },
                    shown = "${brightness.toInt()}%",
                )
            }

            USeparator()

            UAccordion(
                listOf(
                    UAccordionItem("wifi", "Wi-Fi networks", icon = Lucide.Wifi, disabled = !wifiOn),
                    UAccordionItem("bluetooth", "Bluetooth devices", icon = Lucide.Bluetooth, disabled = !bluetoothOn),
                    UAccordionItem("output", "Sound output: $output", icon = Lucide.Speaker),
                ),
                open,
                { open = it },
            ) { item ->
                Column(spacing = 2, modifier = Modifier.hExpand()) {
                    when (item.id) {
                        "wifi" -> networks.forEach { device ->
                            PickRow(
                                device.name,
                                device.icon,
                                width = ROW_WIDTH,
                                onClick = { network = device.name },
                                trailing = if (network == device.name) "connected" else device.detail,
                                picked = network == device.name,
                            )
                        }

                        "bluetooth" -> bluetoothDevices.forEach { device ->
                            val on = device.name in connected
                            PickRow(
                                device.name,
                                device.icon,
                                width = ROW_WIDTH,
                                onClick = { connected = if (on) connected - device.name else connected + device.name },
                                trailing = if (on) device.detail.takeUnless { it == "not connected" } ?: "connected"
                                else "not connected",
                                picked = on,
                            )
                        }

                        else -> outputs.forEach { device ->
                            PickRow(
                                device.name,
                                device.icon,
                                width = ROW_WIDTH,
                                onClick = { output = device.name },
                                trailing = device.detail,
                                picked = output == device.name,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val TILE_WIDTH = 132
private const val ROW_WIDTH = 276

/** Who is signed in, the battery and what ends a session. */
@Composable
private fun UserLine() {
    Row(spacing = 8, modifier = Modifier.hExpand()) {
        UAvatar("Anna Boyko", size = USize.Sm, modifier = Modifier.align(v = Align.Center))
        Label("Anna", modifier = Modifier.extraBold().align(v = Align.Center))
        UBadge(
            "72%",
            leadingIcon = Lucide.BatteryMedium,
            color = UColor.Neutral,
            modifier = Modifier.align(v = Align.Center),
        )
        Box(Modifier.weight())
        Action("Settings", Lucide.Settings)
        Action("Lock", Lucide.Lock)
        Action("Power off", Lucide.Power)
    }
}

@Composable
private fun Action(label: String, icon: IconRef) {
    UTooltip(label) { trigger ->
        UButton(
            onClick = trigger.onClick,
            modifier = trigger.modifier,
            variant = UVariant.Soft,
            color = UColor.Neutral,
            size = USize.Sm,
            leadingIcon = icon,
            accessibleLabel = label,
        )
    }
}

@Composable
private fun TileRow(content: @Composable () -> Unit) {
    Row(spacing = 8, homogeneous = true, modifier = Modifier.hExpand()) { content() }
}

/** A toggle as large as a thumb: an icon, what it switches and the state it is in. */
@Composable
private fun Tile(
    title: String,
    state: String,
    icon: IconRef,
    on: Boolean,
    disabled: Boolean = false,
    onToggle: (Boolean) -> Unit,
) {
    val color = if (on) UColor.Primary else UColor.Neutral
    val variant = if (on) UVariant.Solid else UVariant.Soft
    val foreground = UTheme.tokens.colors.variantStyle(color, variant).foreground
    UButton(
        onClick = { onToggle(!on) },
        color = color,
        variant = variant,
        disabled = disabled,
        accessibleLabel = "$title: $state",
        modifier = Modifier
            .align(h = Align.Fill)
            .padding(horizontal = 12, vertical = 8)
            .semantics(Semantics(pressed = if (on) Tristate.True else Tristate.False)),
    ) {
        Row(spacing = 10, modifier = Modifier.width(TILE_WIDTH)) {
            Icon(icon, modifier = Modifier.align(v = Align.Center), size = 18, color = foreground)
            Column(spacing = 1, modifier = Modifier.hExpand()) {
                Label(title, align = 0f, ellipsize = true, modifier = Modifier.extraBold())
                Label(state, align = 0f, ellipsize = true, modifier = Modifier.uFont(11))
            }
        }
    }
}

/** A slider with a button before it that mutes it, and its value after it. */
@Composable
private fun Level(
    name: String,
    icon: IconRef,
    value: Float,
    onValueChange: (Float) -> Unit,
    disabled: Boolean,
    muteLabel: String,
    onMute: () -> Unit,
    shown: String,
) {
    Row(spacing = 10, modifier = Modifier.hExpand()) {
        UButton(
            onClick = onMute,
            variant = UVariant.Ghost,
            color = UColor.Neutral,
            size = USize.Sm,
            leadingIcon = icon,
            accessibleLabel = muteLabel,
            modifier = Modifier.align(v = Align.Center),
        )
        USlider(
            value,
            onValueChange,
            accessibleLabel = name,
            disabled = disabled,
            valueText = { "${it.toInt()}%" },
            modifier = Modifier.hExpand(),
        )
        Label(shown, align = 1f, modifier = muted().width(64).align(v = Align.Center))
    }
}
