// ---------------------------------------------------------------------------
// The settings window of a shell: sections on the left, the settings of one on the right. The data
// is made up; what the widgets change stays in the block the window is shown in.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.hExpand
import dev.knshell.compose.width
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UKbd
import dev.knshell.uikit.components.feedback.UProgress
import dev.knshell.uikit.components.form.URadioGroup
import dev.knshell.uikit.components.form.URadioItem
import dev.knshell.uikit.components.form.USelect
import dev.knshell.uikit.components.form.USlider
import dev.knshell.uikit.components.form.USwitch
import dev.knshell.uikit.components.navigation.UTabItem
import dev.knshell.uikit.components.navigation.UTabs
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UOrientation
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant

private val sections = listOf(
    UTabItem("appearance", "Appearance", icon = Lucide.Palette),
    UTabItem("sound", "Sound", icon = Lucide.Volume2),
    UTabItem("notifications", "Notifications", icon = Lucide.Bell),
    UTabItem("power", "Power", icon = Lucide.BatteryMedium),
    UTabItem("about", "About", icon = Lucide.Info),
)

/** A window of settings, opened on the [section] with that id. */
@Composable
fun SettingsWindow(section: String = "appearance") {
    var selected by remember { mutableStateOf(section) }
    ShellWindow(
        title = "Settings",
        icon = Lucide.Settings,
        actions = {
            UButton(
                onClick = {},
                variant = UVariant.Ghost,
                color = UColor.Neutral,
                size = USize.Sm,
                leadingIcon = Lucide.X,
                accessibleLabel = "Close settings",
            )
        },
    ) {
        UTabs(
            sections,
            selected,
            { selected = it },
            orientation = UOrientation.Vertical,
            accessibleLabel = "Settings sections",
            modifier = Modifier.hExpand(),
        ) { item ->
            Column(spacing = 14, modifier = Modifier.hExpand()) {
                when (item.id) {
                    "appearance" -> Appearance()
                    "sound" -> Sound()
                    "notifications" -> NotificationSettings()
                    "power" -> Power()
                    else -> About()
                }
            }
        }
    }
}

@Composable
private fun Appearance() {
    var mode by remember { mutableStateOf("dark") }
    var font by remember { mutableStateOf<String?>("Adwaita Sans") }
    var scale by remember { mutableStateOf(100f) }
    var animations by remember { mutableStateOf(true) }
    var wallpaperColors by remember { mutableStateOf(true) }
    SettingGroup(
        "Theme",
        listOf(
            {
                URadioGroup(
                    listOf(
                        URadioItem("light", "Light"),
                        URadioItem("dark", "Dark"),
                        URadioItem("auto", "By time of day", description = "Dark after sunset"),
                    ),
                    mode,
                    { mode = it },
                    legend = "Mode",
                )
            },
            {
                SettingRow("Colours from the wallpaper", "The palette changes with the wallpaper") {
                    USwitch(wallpaperColors, { wallpaperColors = it }, accessibleLabel = "Colours from the wallpaper")
                }
            },
        ),
    )
    SettingGroup(
        "Text and motion",
        listOf(
            {
                SettingRow("Font") {
                    USelect(
                        listOf("Adwaita Sans", "Inter", "JetBrains Mono"),
                        font,
                        { font = it },
                        label = { it },
                        accessibleLabel = "Font",
                    )
                }
            },
            {
                SettingRow("Scale", "${scale.toInt()}%") {
                    USlider(
                        scale,
                        { scale = it },
                        accessibleLabel = "Scale",
                        range = 75f..200f,
                        step = 25f,
                        valueText = { "${it.toInt()}%" },
                        modifier = Modifier.width(200),
                    )
                }
            },
            {
                SettingRow("Animations") {
                    USwitch(animations, { animations = it }, accessibleLabel = "Animations")
                }
            },
        ),
    )
}

@Composable
private fun Sound() {
    var output by remember { mutableStateOf<String?>("Headphones") }
    var input by remember { mutableStateOf<String?>("Built-in microphone") }
    var volume by remember { mutableStateOf(65f) }
    var gain by remember { mutableStateOf(40f) }
    var noise by remember { mutableStateOf(true) }
    SettingGroup(
        "Output",
        listOf(
            {
                SettingRow("Device") {
                    USelect(
                        listOf("Headphones", "Speakers", "HDMI monitor"),
                        output,
                        { output = it },
                        label = { it },
                        accessibleLabel = "Output device",
                    )
                }
            },
            {
                SettingRow("Volume", "${volume.toInt()}%") {
                    USlider(volume, { volume = it }, accessibleLabel = "Output volume", modifier = Modifier.width(200))
                }
            },
        ),
    )
    SettingGroup(
        "Input",
        listOf(
            {
                SettingRow("Device") {
                    USelect(
                        listOf("Built-in microphone", "USB microphone"),
                        input,
                        { input = it },
                        label = { it },
                        accessibleLabel = "Input device",
                    )
                }
            },
            {
                SettingRow("Sensitivity", "${gain.toInt()}%") {
                    USlider(gain, { gain = it }, accessibleLabel = "Microphone sensitivity", modifier = Modifier.width(200))
                }
            },
            {
                // Made-up signal: the level a microphone would report.
                SettingRow("Signal level") {
                    UProgress(
                        gain / 100f * 0.8f,
                        accessibleLabel = "Microphone signal level",
                        color = UColor.Success,
                        modifier = Modifier.width(200),
                    )
                }
            },
            {
                SettingRow("Noise suppression", "Uses a little more CPU") {
                    USwitch(noise, { noise = it }, accessibleLabel = "Noise suppression")
                }
            },
        ),
    )
}

@Composable
private fun NotificationSettings() {
    var quiet by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(setOf("Chat", "Mail", "Calendar")) }
    var position by remember { mutableStateOf("top") }
    SettingGroup(
        "General",
        listOf(
            {
                SettingRow("Do not disturb", "Show urgent ones only") {
                    USwitch(quiet, { quiet = it }, accessibleLabel = "Do not disturb")
                }
            },
            {
                URadioGroup(
                    listOf(URadioItem("top", "Top right"), URadioItem("bottom", "Bottom right")),
                    position,
                    { position = it },
                    legend = "Position",
                )
            },
        ),
    )
    SettingGroup(
        "Apps",
        listOf("Chat", "Mail", "Calendar", "Updates").map { app ->
            {
                SettingRow(app) {
                    USwitch(
                        app in allowed,
                        { on -> allowed = if (on) allowed + app else allowed - app },
                        disabled = quiet,
                        accessibleLabel = "Notifications: $app",
                    )
                }
            }
        },
    )
}

@Composable
private fun Power() {
    var profile by remember { mutableStateOf("balanced") }
    var sleep by remember { mutableStateOf<String?>("15 minutes") }
    var dim by remember { mutableStateOf(true) }
    SettingGroup(
        "Battery",
        listOf(
            {
                SettingRow("72% charged", "About 4 h 10 min") {
                    UProgress(0.72f, accessibleLabel = "Battery charge", modifier = Modifier.width(200))
                }
            },
        ),
    )
    SettingGroup(
        "Mode",
        listOf(
            {
                URadioGroup(
                    listOf(
                        URadioItem("saver", "Power saver", description = "Longer without a socket"),
                        URadioItem("balanced", "Balanced"),
                        URadioItem("performance", "Performance", description = "Louder fans"),
                    ),
                    profile,
                    { profile = it },
                    legend = "Power profile",
                )
            },
        ),
    )
    SettingGroup(
        "Screen",
        listOf(
            {
                SettingRow("Suspend after") {
                    USelect(
                        listOf("5 minutes", "15 minutes", "30 minutes", "Never"),
                        sleep,
                        { sleep = it },
                        label = { it },
                        accessibleLabel = "Suspend after",
                    )
                }
            },
            {
                SettingRow("Dim before sleep") {
                    USwitch(dim, { dim = it }, accessibleLabel = "Dim before sleep")
                }
            },
        ),
    )
}

@Composable
private fun About() {
    SettingGroup(
        "Computer",
        listOf(
            "System" to "Arch Linux",
            "Kernel" to "Linux 7.1",
            "Processor" to "8 cores, 16 threads",
            "Memory" to "32 GB",
        ).map { (name, value) -> { SettingRow(name) { Label(value, modifier = muted(13)) } } },
    )
    SettingGroup(
        "Shell",
        listOf(
            {
                SettingRow("kn-shell", "An example on the kn-shell UI kit") {
                    UBadge("Up to date", color = UColor.Success, leadingIcon = Lucide.Check)
                }
            },
            { SettingRow("Search settings") { UKbd(listOf("Super", "I")) } },
        ),
    )
}
