// ---------------------------------------------------------------------------
// The canvas of a shell's own windows, put together from the kit.
// ---------------------------------------------------------------------------

package canvases

import dev.knshell.atlas.dsl.canvas

val shellWindows = canvas("Вікна шелу", category = "Showcase", rowWidth = 1480) {
    section("Налаштування") {
        block("Вигляд", width = 720) { SettingsWindow("appearance") }
        block("Звук", width = 720) { SettingsWindow("sound") }
    }
    section("Системне вікно") {
        block("Швидкі налаштування", width = 400) { QuickSettings() }
        block("Пристрої Bluetooth розкрито", width = 400) { QuickSettings(expanded = "bluetooth") }
    }
    section("Плеєр") {
        block("Плеєр із чергою", width = 400) { MediaPlayer() }
        block("Мініплеєр", width = 440) { MiniPlayer() }
    }
    section("Системні індикатори") {
        block("Монітор", width = 900) { SystemMonitor() }
        block("Для панелі", width = 440) { BarIndicators() }
    }
}
