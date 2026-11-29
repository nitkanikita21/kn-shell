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
    Device("home-5G", "5 ГГц", Lucide.Wifi),
    Device("office", "захищена", Lucide.Wifi),
    Device("guest", "відкрита", Lucide.Wifi),
)

private val bluetoothDevices = listOf(
    Device("Навушники", "заряд 80 %", Lucide.Headphones),
    Device("Миша", "заряд 45 %", Lucide.Mouse),
    Device("Телефон", "не підключено", Lucide.Smartphone),
)

private val outputs = listOf(
    Device("Навушники", "Bluetooth", Lucide.Headphones),
    Device("Динаміки", "вбудовані", Lucide.Speaker),
    Device("HDMI-монітор", "DisplayPort", Lucide.Monitor),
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
    var connected by remember { mutableStateOf(setOf("Навушники", "Миша")) }
    var output by remember { mutableStateOf("Навушники") }
    var open by remember { mutableStateOf(setOfNotNull(expanded)) }

    val wifiOn = wifi && !flight
    val bluetoothOn = bluetooth && !flight

    UCard(
        accessibleLabel = "Швидкі налаштування",
        modifier = Modifier.hExpand(),
        header = { UserLine() },
    ) {
        Column(spacing = 14, modifier = Modifier.hExpand()) {
            Column(spacing = 8, modifier = Modifier.hExpand()) {
                TileRow {
                    Tile("Wi-Fi", if (wifiOn) network else "вимкнено", Lucide.Wifi, wifiOn, flight) { wifi = it }
                    Tile(
                        "Bluetooth",
                        if (bluetoothOn) "пристроїв: ${connected.size}" else "вимкнено",
                        if (bluetoothOn) Lucide.Bluetooth else Lucide.BluetoothOff,
                        bluetoothOn,
                        flight,
                    ) { bluetooth = it }
                }
                TileRow {
                    Tile(
                        "Мікрофон",
                        if (microphone) "увімкнено" else "вимкнено",
                        if (microphone) Lucide.Mic else Lucide.MicOff,
                        microphone,
                    ) { microphone = it }
                    Tile(
                        "Не турбувати",
                        if (quiet) "увімкнено" else "вимкнено",
                        if (quiet) Lucide.BellOff else Lucide.Bell,
                        quiet,
                    ) { quiet = it }
                }
                TileRow {
                    Tile("Нічне світло", if (night) "3400 K" else "вимкнено", Lucide.Moon, night) { night = it }
                    Tile("Режим польоту", if (flight) "увімкнено" else "вимкнено", Lucide.Plane, flight) { flight = it }
                }
            }

            Column(spacing = 10, modifier = Modifier.hExpand()) {
                Level(
                    "Гучність",
                    if (sound) Lucide.Volume2 else Lucide.VolumeX,
                    volume,
                    { volume = it; sound = true },
                    disabled = false,
                    muteLabel = if (sound) "Вимкнути звук" else "Увімкнути звук",
                    onMute = { sound = !sound },
                    shown = if (sound) "${volume.toInt()} %" else "без звуку",
                )
                Level(
                    "Мікрофон",
                    if (microphone) Lucide.Mic else Lucide.MicOff,
                    gain,
                    { gain = it },
                    disabled = !microphone,
                    muteLabel = if (microphone) "Вимкнути мікрофон" else "Увімкнути мікрофон",
                    onMute = { microphone = !microphone },
                    shown = if (microphone) "${gain.toInt()} %" else "вимкнено",
                )
                Level(
                    "Яскравість",
                    Lucide.Sun,
                    brightness,
                    { brightness = it },
                    disabled = false,
                    muteLabel = "Повна яскравість",
                    onMute = { brightness = 100f },
                    shown = "${brightness.toInt()} %",
                )
            }

            USeparator()

            UAccordion(
                listOf(
                    UAccordionItem("wifi", "Мережі Wi-Fi", icon = Lucide.Wifi, disabled = !wifiOn),
                    UAccordionItem("bluetooth", "Пристрої Bluetooth", icon = Lucide.Bluetooth, disabled = !bluetoothOn),
                    UAccordionItem("output", "Вивід звуку: $output", icon = Lucide.Speaker),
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
                                trailing = if (network == device.name) "підключено" else device.detail,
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
                                trailing = if (on) device.detail.takeUnless { it == "не підключено" } ?: "підключено"
                                else "не підключено",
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
        UAvatar("Анна Бойко", size = USize.Sm, modifier = Modifier.align(v = Align.Center))
        Label("Анна", modifier = Modifier.extraBold().align(v = Align.Center))
        UBadge(
            "72 %",
            leadingIcon = Lucide.BatteryMedium,
            color = UColor.Neutral,
            modifier = Modifier.align(v = Align.Center),
        )
        Box(Modifier.weight())
        Action("Налаштування", Lucide.Settings)
        Action("Заблокувати", Lucide.Lock)
        Action("Вимкнути", Lucide.Power)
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
            valueText = { "${it.toInt()} %" },
            modifier = Modifier.hExpand(),
        )
        Label(shown, align = 1f, modifier = muted().width(64).align(v = Align.Center))
    }
}
