package dev.knshell.app.core.config

import dev.knshell.core.SettingValue
import dev.knshell.core.SettingsException
import dev.knshell.core.settingsSet
import dev.knshell.core.settingsSetChildren
import dev.knshell.core.settingsUnset

/**
 * A node of the settings file: its name and its first argument, the way the layers match nodes.
 * `SettingTarget("theme")`, `SettingTarget("bar", "main")`.
 */
data class SettingTarget(val node: String, val arg: String? = null) {
    override fun toString(): String = if (arg == null) node else "$node:$arg"

    companion object {
        /** `theme` or `bar:main`. */
        fun parse(text: String): SettingTarget {
            val node = text.substringBefore(':')
            val arg = text.substringAfter(':', missingDelimiterValue = "").takeIf { ':' in text }
            require(node.isNotEmpty()) { "a setting needs a node, e.g. theme or bar:main" }
            return SettingTarget(node, arg)
        }
    }
}

/**
 * Writes `settings.kdl`, the layer the settings GUI owns. Every call edits one property or one node and
 * keeps the rest of the file as it is; the config watcher then reloads the merged config by itself.
 *
 * A file that does not parse is left untouched and the call fails. Calls read and write the file, so a
 * GUI makes them off the GTK main thread.
 */
class SettingsStore(val path: String) {

    fun set(target: SettingTarget, key: String, value: SettingValue): Result<Unit> = attempt {
        settingsSet(path, target.node, target.arg, key, value)
    }

    fun set(target: SettingTarget, key: String, value: String) = set(target, key, SettingValue.Text(value))

    fun set(target: SettingTarget, key: String, value: Long) = set(target, key, SettingValue.Integer(value))

    fun set(target: SettingTarget, key: String, value: Double) = set(target, key, SettingValue.Decimal(value))

    fun set(target: SettingTarget, key: String, value: Boolean) = set(target, key, SettingValue.Flag(value))

    /** Removes the property [key], or the whole node when [key] is null; a node left empty goes too. */
    fun unset(target: SettingTarget, key: String? = null): Result<Unit> = attempt {
        settingsUnset(path, target.node, target.arg, key)
    }

    /** Replaces the children of the node with the KDL text [kdl], e.g. `end { cpu; ram }`; "" removes them. */
    fun setChildren(target: SettingTarget, kdl: String): Result<Unit> = attempt {
        settingsSetChildren(path, target.node, target.arg, kdl)
    }

    private inline fun attempt(edit: () -> Unit): Result<Unit> = try {
        edit()
        Result.success(Unit)
    } catch (e: SettingsException.Failed) {
        Result.failure(IllegalStateException(e.reason, e))
    }

    companion object {
        /**
         * A value typed on the command line: `#true`/`#false` (or `true`/`false`), a whole number, a
         * decimal number, otherwise text.
         */
        fun parseValue(text: String): SettingValue = when {
            text == "#true" || text == "true" -> SettingValue.Flag(true)
            text == "#false" || text == "false" -> SettingValue.Flag(false)
            text.toLongOrNull() != null -> SettingValue.Integer(text.toLong())
            text.toDoubleOrNull() != null && text.any(Char::isDigit) -> SettingValue.Decimal(text.toDouble())
            else -> SettingValue.Text(text)
        }
    }
}
