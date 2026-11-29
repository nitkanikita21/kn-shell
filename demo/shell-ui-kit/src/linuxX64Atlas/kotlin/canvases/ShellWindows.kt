// ---------------------------------------------------------------------------
// The canvas of a shell's own windows, put together from the kit.
// ---------------------------------------------------------------------------

package canvases

import dev.knshell.atlas.dsl.canvas

val shellWindows = canvas("Shell windows", category = "Showcase", rowWidth = 1480) {
    section("Settings") {
        block("Appearance", width = 720) { SettingsWindow("appearance") }
        block("Sound", width = 720) { SettingsWindow("sound") }
    }
    section("System window") {
        block("Quick settings", width = 400) { QuickSettings() }
        block("Bluetooth devices expanded", width = 400) { QuickSettings(expanded = "bluetooth") }
    }
    section("Player") {
        block("Player with a queue", width = 400) { MediaPlayer() }
        block("Mini player", width = 440) { MiniPlayer() }
    }
    section("System indicators") {
        block("Monitor", width = 900) { SystemMonitor() }
        block("For the bar", width = 440) { BarIndicators() }
    }
}
