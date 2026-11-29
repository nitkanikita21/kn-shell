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
    UTabItem("appearance", "Вигляд", icon = Lucide.Palette),
    UTabItem("sound", "Звук", icon = Lucide.Volume2),
    UTabItem("notifications", "Сповіщення", icon = Lucide.Bell),
    UTabItem("power", "Живлення", icon = Lucide.BatteryMedium),
    UTabItem("about", "Про систему", icon = Lucide.Info),
)

/** A window of settings, opened on the [section] with that id. */
@Composable
fun SettingsWindow(section: String = "appearance") {
    var selected by remember { mutableStateOf(section) }
    ShellWindow(
        title = "Налаштування",
        icon = Lucide.Settings,
        actions = {
            UButton(
                onClick = {},
                variant = UVariant.Ghost,
                color = UColor.Neutral,
                size = USize.Sm,
                leadingIcon = Lucide.X,
                accessibleLabel = "Закрити налаштування",
            )
        },
    ) {
        UTabs(
            sections,
            selected,
            { selected = it },
            orientation = UOrientation.Vertical,
            accessibleLabel = "Розділи налаштувань",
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
        "Тема",
        listOf(
            {
                URadioGroup(
                    listOf(
                        URadioItem("light", "Світла"),
                        URadioItem("dark", "Темна"),
                        URadioItem("auto", "За часом доби", description = "Темна після заходу сонця"),
                    ),
                    mode,
                    { mode = it },
                    legend = "Режим",
                )
            },
            {
                SettingRow("Кольори зі шпалер", "Палітра оновлюється разом із шпалерами") {
                    USwitch(wallpaperColors, { wallpaperColors = it }, accessibleLabel = "Кольори зі шпалер")
                }
            },
        ),
    )
    SettingGroup(
        "Текст і рух",
        listOf(
            {
                SettingRow("Шрифт") {
                    USelect(
                        listOf("Adwaita Sans", "Inter", "JetBrains Mono"),
                        font,
                        { font = it },
                        label = { it },
                        accessibleLabel = "Шрифт",
                    )
                }
            },
            {
                SettingRow("Масштаб", "${scale.toInt()} %") {
                    USlider(
                        scale,
                        { scale = it },
                        accessibleLabel = "Масштаб",
                        range = 75f..200f,
                        step = 25f,
                        valueText = { "${it.toInt()} %" },
                        modifier = Modifier.width(200),
                    )
                }
            },
            {
                SettingRow("Анімації") {
                    USwitch(animations, { animations = it }, accessibleLabel = "Анімації")
                }
            },
        ),
    )
}

@Composable
private fun Sound() {
    var output by remember { mutableStateOf<String?>("Навушники") }
    var input by remember { mutableStateOf<String?>("Вбудований мікрофон") }
    var volume by remember { mutableStateOf(65f) }
    var gain by remember { mutableStateOf(40f) }
    var noise by remember { mutableStateOf(true) }
    SettingGroup(
        "Вихід",
        listOf(
            {
                SettingRow("Пристрій") {
                    USelect(
                        listOf("Навушники", "Динаміки", "HDMI-монітор"),
                        output,
                        { output = it },
                        label = { it },
                        accessibleLabel = "Пристрій виводу",
                    )
                }
            },
            {
                SettingRow("Гучність", "${volume.toInt()} %") {
                    USlider(volume, { volume = it }, accessibleLabel = "Гучність виводу", modifier = Modifier.width(200))
                }
            },
        ),
    )
    SettingGroup(
        "Вхід",
        listOf(
            {
                SettingRow("Пристрій") {
                    USelect(
                        listOf("Вбудований мікрофон", "USB-мікрофон"),
                        input,
                        { input = it },
                        label = { it },
                        accessibleLabel = "Пристрій введення",
                    )
                }
            },
            {
                SettingRow("Чутливість", "${gain.toInt()} %") {
                    USlider(gain, { gain = it }, accessibleLabel = "Чутливість мікрофона", modifier = Modifier.width(200))
                }
            },
            {
                // Made-up signal: the level a microphone would report.
                SettingRow("Рівень сигналу") {
                    UProgress(
                        gain / 100f * 0.8f,
                        accessibleLabel = "Рівень сигналу мікрофона",
                        color = UColor.Success,
                        modifier = Modifier.width(200),
                    )
                }
            },
            {
                SettingRow("Прибирати шум", "Трохи навантажує процесор") {
                    USwitch(noise, { noise = it }, accessibleLabel = "Прибирати шум")
                }
            },
        ),
    )
}

@Composable
private fun NotificationSettings() {
    var quiet by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(setOf("Чат", "Пошта", "Календар")) }
    var position by remember { mutableStateOf("top") }
    SettingGroup(
        "Загальні",
        listOf(
            {
                SettingRow("Не турбувати", "Показувати лише термінові") {
                    USwitch(quiet, { quiet = it }, accessibleLabel = "Не турбувати")
                }
            },
            {
                URadioGroup(
                    listOf(URadioItem("top", "Згори праворуч"), URadioItem("bottom", "Знизу праворуч")),
                    position,
                    { position = it },
                    legend = "Де показувати",
                )
            },
        ),
    )
    SettingGroup(
        "Програми",
        listOf("Чат", "Пошта", "Календар", "Оновлення").map { app ->
            {
                SettingRow(app) {
                    USwitch(
                        app in allowed,
                        { on -> allowed = if (on) allowed + app else allowed - app },
                        disabled = quiet,
                        accessibleLabel = "Сповіщення: $app",
                    )
                }
            }
        },
    )
}

@Composable
private fun Power() {
    var profile by remember { mutableStateOf("balanced") }
    var sleep by remember { mutableStateOf<String?>("15 хвилин") }
    var dim by remember { mutableStateOf(true) }
    SettingGroup(
        "Акумулятор",
        listOf(
            {
                SettingRow("Заряд 72 %", "Приблизно 4 год 10 хв") {
                    UProgress(0.72f, accessibleLabel = "Заряд акумулятора", modifier = Modifier.width(200))
                }
            },
        ),
    )
    SettingGroup(
        "Режим",
        listOf(
            {
                URadioGroup(
                    listOf(
                        URadioItem("saver", "Ощадний", description = "Довше без розетки"),
                        URadioItem("balanced", "Збалансований"),
                        URadioItem("performance", "Продуктивний", description = "Гучніші вентилятори"),
                    ),
                    profile,
                    { profile = it },
                    legend = "Профіль живлення",
                )
            },
        ),
    )
    SettingGroup(
        "Екран",
        listOf(
            {
                SettingRow("Присипляти через") {
                    USelect(
                        listOf("5 хвилин", "15 хвилин", "30 хвилин", "Ніколи"),
                        sleep,
                        { sleep = it },
                        label = { it },
                        accessibleLabel = "Присипляти через",
                    )
                }
            },
            {
                SettingRow("Пригасати перед сном") {
                    USwitch(dim, { dim = it }, accessibleLabel = "Пригасати перед сном")
                }
            },
        ),
    )
}

@Composable
private fun About() {
    SettingGroup(
        "Комп'ютер",
        listOf(
            "Система" to "Arch Linux",
            "Ядро" to "Linux 7.1",
            "Процесор" to "8 ядер, 16 потоків",
            "Пам'ять" to "32 ГБ",
        ).map { (name, value) -> { SettingRow(name) { Label(value, modifier = muted(13)) } } },
    )
    SettingGroup(
        "Шел",
        listOf(
            {
                SettingRow("kn-shell", "Приклад на kn-shell UI kit") {
                    UBadge("Актуальна версія", color = UColor.Success, leadingIcon = Lucide.Check)
                }
            },
            { SettingRow("Пошук налаштувань") { UKbd(listOf("Super", "I")) } },
        ),
    )
}
