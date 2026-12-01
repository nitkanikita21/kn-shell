package dev.knshell.app.core.config

import dev.knshell.app.core.surfaces.OutputTarget
import dev.knshell.compose.Color
import dev.knshell.uikit.theme.THEME_TOKEN_NAMES
import dev.knshell.uikit.theme.ThemeMode
import dev.knshell.uikit.theme.ThemeTuning
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The outcome of [decodeConfig]: a whole config, or the first problem found in the file. */
sealed interface ConfigResult {
    data class Ok(val config: ShellConfig) : ConfigResult

    /** [message] reads `<file>:<line>: <what is wrong>`. */
    data class Invalid(val message: String) : ConfigResult
}

/**
 * Maps the KDL tree to a [ShellConfig] by the schema of the config file. Stops at the first error.
 *
 * Widget entries are not validated here: their params go to the widget that decodes them, so a bad
 * widget shows as a placeholder in its place instead of rejecting the whole file.
 */
fun decodeConfig(tree: KdlTree): ConfigResult = try {
    ConfigResult.Ok(Decoder(tree.file).decodeDocument(tree.nodes))
} catch (e: ConfigError) {
    ConfigResult.Invalid(e.text)
}

/** Raised by the decoder at the first problem; never escapes [decodeConfig]. */
private class ConfigError(val text: String) : RuntimeException(text)

private class Decoder(private val file: String) {

    fun decodeDocument(nodes: List<KdlNode>): ShellConfig {
        val bars = mutableListOf<BarConfig>()
        val barLines = mutableMapOf<String, Int>()
        var theme: ThemeConfig? = null

        for (node in nodes) {
            when (node.name) {
                "bar" -> {
                    val bar = decodeBar(node)
                    if (barLines.put(bar.id, node.line) != null) fail(node, "duplicate bar id \"${bar.id}\"")
                    bars += bar
                }
                "theme" -> {
                    if (theme != null) fail(node, "theme is given twice")
                    theme = decodeTheme(node)
                }
                else -> fail(node, "unknown node \"${node.name}\"; expected bar or theme")
            }
        }
        return ShellConfig(bars = bars, theme = theme ?: ThemeConfig())
    }

    private fun decodeBar(node: KdlNode): BarConfig {
        val id = when (node.args.size) {
            0 -> fail(node, "bar needs an id, e.g. bar \"main\"")
            1 -> node.args[0].takeIf { it.isString }?.content
                ?: fail(node, "bar id must be a string")
            else -> fail(node, "bar takes one id, got ${node.args.size} arguments")
        }
        var position = BarPosition.Top
        var output: OutputTarget = OutputTarget.Default
        for ((key, value) in node.props) {
            when (key) {
                "position" -> position = when (stringValue(node, key, value)) {
                    "top" -> BarPosition.Top
                    "bottom" -> BarPosition.Bottom
                    else -> fail(node, "bar position must be \"top\" or \"bottom\"")
                }
                "output" -> output = OutputTarget.parse(
                    stringValue(node, key, value).ifBlank { fail(node, "bar output must be \"*\" or a monitor such as \"DP-1\"") },
                )
                else -> fail(node, "unknown property \"$key\" on bar")
            }
        }

        val sections = mutableMapOf<String, List<WidgetEntry>>()
        for (child in node.children) {
            if (child.name !in SECTIONS) {
                fail(child, "unknown node \"${child.name}\" in bar; expected start, center or end")
            }
            if (child.name in sections) fail(child, "${child.name} is given twice in bar \"$id\"")
            if (child.args.isNotEmpty()) fail(child, "${child.name} takes no arguments")
            if (child.props.isNotEmpty()) fail(child, "${child.name} takes no properties")
            sections[child.name] = child.children.map(::decodeWidget)
        }

        return BarConfig(
            id = id,
            position = position,
            output = output,
            start = sections["start"].orEmpty(),
            center = sections["center"].orEmpty(),
            end = sections["end"].orEmpty(),
        )
    }

    private fun decodeWidget(node: KdlNode): WidgetEntry {
        if (node.args.isNotEmpty()) fail(node, "widget \"${node.name}\" takes no arguments")
        if (node.children.isNotEmpty()) fail(node, "widget \"${node.name}\" takes no children")
        // on-click is for every widget, so it is not one of the widget's own params.
        val onClick = node.props[ON_CLICK]?.let { stringValue(node, ON_CLICK, it) }
        val params = JsonObject(node.props.filterKeys { it != ON_CLICK })
        return WidgetEntry(id = node.name, params = params, onClick = onClick)
    }

    private fun decodeTheme(node: KdlNode): ThemeConfig {
        if (node.args.isNotEmpty()) fail(node, "theme takes no arguments")

        var mode = ThemeMode.Dark
        var tuning = ThemeTuning.Balanced
        var source = ThemeSource.Wallpaper
        var colors = emptyList<Color>()
        for ((key, value) in node.props) {
            when (key) {
                "mode" -> {
                    val name = stringValue(node, key, value)
                    mode = ThemeMode.entries.firstOrNull { it.name.lowercase() == name }
                        ?: fail(node, "theme mode must be \"auto\", \"dark\" or \"light\"")
                }
                "tuning" -> {
                    val name = stringValue(node, key, value)
                    tuning = ThemeTuning.presets.firstOrNull { it.first == name }?.second
                        ?: fail(node, "theme tuning must be one of ${ThemeTuning.presets.joinToString { "\"${it.first}\"" }}")
                }
                "source" -> {
                    val name = stringValue(node, key, value)
                    source = ThemeSource.entries.firstOrNull { it.name.lowercase() == name }
                        ?: fail(node, "theme source must be \"wallpaper\", \"grayscale\" or \"colors\"")
                }
                "colors" -> colors = stringValue(node, key, value).split(' ').filter { it.isNotEmpty() }.map { hex ->
                    Color.parseHex(hex) ?: fail(node, "\"$hex\" in theme colors is not a colour like \"#89b4fa\"")
                }
                else -> fail(node, "unknown property \"$key\" on theme")
            }
        }
        if (source == ThemeSource.Colors && colors.isEmpty()) fail(node, "theme source=\"colors\" needs colors=\"#rrggbb …\"")

        val overrides = mutableMapOf<String, Color>()
        for (child in node.children) {
            if (child.name != "override") fail(child, "unknown node \"${child.name}\" in theme; expected override")
            if (child.args.isNotEmpty() || child.children.isNotEmpty()) fail(child, "override takes only token=\"#rrggbb\" properties")
            for ((token, value) in child.props) {
                if (token !in THEME_TOKEN_NAMES) fail(child, "unknown token \"$token\"; known: ${THEME_TOKEN_NAMES.joinToString()}")
                val hex = stringValue(child, token, value)
                overrides[token] = Color.parseHex(hex) ?: fail(child, "\"$hex\" for $token is not a colour like \"#1e1e2e\"")
            }
        }
        return ThemeConfig(mode = mode, tuning = tuning, source = source, colors = colors, overrides = overrides)
    }

    /** A property that must hold a string; the message names the property when it does not. */
    private fun stringValue(node: KdlNode, key: String, value: JsonElement): String =
        (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: fail(node, "property \"$key\" must be a string")

    private fun fail(node: KdlNode, what: String): Nothing = throw ConfigError("${node.file ?: file}:${node.line}: $what")

    private companion object {
        val SECTIONS = setOf("start", "center", "end")
        /** The property every widget takes: the command line to run on click. */
        const val ON_CLICK = "on-click"
    }
}
