package dev.knshell.app.core.config

import dev.knshell.core.ConfigEvent
import dev.knshell.core.SettingValue
import dev.knshell.core.loadConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.toKString
import kotlinx.serialization.json.Json

class SettingsStoreTest {

    @Test
    fun aSettingWrittenByTheStoreOverridesTheConfigFile() {
        val dir = tempDir()
        val config = "$dir/config.kdl"
        val settings = "$dir/settings.kdl"
        writeText(config, "bar \"main\" position=\"top\" {\n    end { cpu }\n}\ntheme mode=\"dark\"\n")
        val store = SettingsStore(settings)

        assertTrue(store.set(SettingTarget("bar", "main"), "position", "bottom").isSuccess)
        assertTrue(store.set(SettingTarget("theme"), "mode", "light").isSuccess)

        val event = loadConfig(listOf(config, settings))
        assertIs<ConfigEvent.Loaded>(event)
        val result = decodeConfig(Json.decodeFromString<KdlTree>(event.tree))
        assertIs<ConfigResult.Ok>(result)
        assertEquals(BarPosition.Bottom, result.config.bars.single().position)
        assertEquals(listOf("cpu"), result.config.bars.single().end.map { it.id }, "the widgets come from config.kdl")
        assertEquals(dev.knshell.uikit.theme.ThemeMode.Light, result.config.theme.mode)

        assertTrue(store.unset(SettingTarget("theme")).isSuccess)
        val reset = loadConfig(listOf(config, settings))
        assertIs<ConfigEvent.Loaded>(reset)
        assertTrue("\"light\"" !in reset.tree)
    }

    @Test
    fun aBrokenSettingsFileIsAFailureAndStaysAsItWas() {
        val dir = tempDir()
        val settings = "$dir/settings.kdl"
        writeText(settings, "theme {\n")
        val result = SettingsStore(settings).set(SettingTarget("theme"), "mode", "light")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("settings.kdl"))
        assertEquals("theme {\n", readText(settings))
    }

    @Test
    fun valuesTypedOnTheCommandLineGetTheirTypes() {
        assertEquals(SettingValue.Flag(true), SettingsStore.parseValue("#true"))
        assertEquals(SettingValue.Integer(3), SettingsStore.parseValue("3"))
        assertEquals(SettingValue.Decimal(0.5), SettingsStore.parseValue("0.5"))
        assertEquals(SettingValue.Text("bottom"), SettingsStore.parseValue("bottom"))
        assertEquals(SettingValue.Text("-"), SettingsStore.parseValue("-"))
        assertEquals(SettingTarget("bar", "main"), SettingTarget.parse("bar:main"))
        assertEquals(SettingTarget("theme"), SettingTarget.parse("theme"))
    }
}

private var counter = 0

/** A new empty directory under /tmp. */
private fun tempDir(): String {
    val dir = "/tmp/kn-shell-settings-test-${platform.posix.getpid()}-${counter++}"
    platform.posix.mkdir(dir, 0x1C0u)
    platform.posix.unlink("$dir/settings.kdl")
    platform.posix.unlink("$dir/config.kdl")
    return dir
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private fun writeText(path: String, text: String) {
    val file = checkNotNull(platform.posix.fopen(path, "w"))
    platform.posix.fputs(text, file)
    platform.posix.fclose(file)
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private fun readText(path: String): String {
    val file = checkNotNull(platform.posix.fopen(path, "r"))
    val out = StringBuilder()
    kotlinx.cinterop.memScoped {
        val buffer = allocArray<kotlinx.cinterop.ByteVar>(4096)
        while (true) {
            val line = platform.posix.fgets(buffer, 4096, file) ?: break
            out.append(line.toKString())
        }
    }
    platform.posix.fclose(file)
    return out.toString()
}
