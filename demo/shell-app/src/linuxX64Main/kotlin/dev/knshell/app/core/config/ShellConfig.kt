package dev.knshell.app.core.config

import dev.knshell.app.core.surfaces.OutputTarget
import dev.knshell.uikit.theme.ThemeMode
import dev.knshell.uikit.theme.ThemeTuning
import kotlinx.serialization.json.JsonObject

/**
 * The whole configuration of the shell. Built by [decodeConfig] from the KDL tree; a config file that
 * leaves something out gets the defaults here.
 */
data class ShellConfig(
    val bars: List<BarConfig> = emptyList(),
    val theme: ThemeConfig = ThemeConfig(),
)

/** The theme: the dark/light choice and how strongly the wallpaper tints the UI. */
data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.Dark,
    val tuning: ThemeTuning = ThemeTuning.Balanced,
)

enum class BarPosition { Top, Bottom }

/** One bar: where it sits, on which monitors, and which widgets it shows in each of its three islands. */
data class BarConfig(
    val id: String,
    val position: BarPosition = BarPosition.Top,
    val output: OutputTarget = OutputTarget.Default,
    val start: List<WidgetEntry> = emptyList(),
    val center: List<WidgetEntry> = emptyList(),
    val end: List<WidgetEntry> = emptyList(),
)

/**
 * One widget in a bar: the id of a registered WidgetFactory and its raw, not yet validated params.
 * [onClick] is the command line run when the widget is clicked, e.g. `theme reload`; null for none.
 */
data class WidgetEntry(
    val id: String,
    val params: JsonObject = JsonObject(emptyMap()),
    val onClick: String? = null,
)
