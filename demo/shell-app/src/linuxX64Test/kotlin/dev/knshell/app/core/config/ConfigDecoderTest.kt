package dev.knshell.app.core.config

import dev.knshell.app.core.surfaces.OutputTarget
import dev.knshell.compose.Color
import dev.knshell.core.ConfigEvent
import dev.knshell.core.parseKdlConfig
import dev.knshell.uikit.theme.ThemeMode
import dev.knshell.uikit.theme.ThemeTuning
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The same text as `config.example.kdl`; the first test checks that it still decodes to the defaults. */
private val EXAMPLE = """
// The kn-shell config. Copy it to ~/.config/kn-shell/config.kdl (or point ${'$'}KN_SHELL_CONFIG at another file).
// The shell reloads the file on every save; a broken file keeps the last valid config and shows a badge in the bar.

// A bar. "main" is its id and must be unique. position is "top" or "bottom".
// output="*" puts it on every monitor, output="DP-1" on one; without output the compositor chooses.
bar "main" position="top" {
// The islands of the bar. Each is optional and may appear once.
    start {
        workspaces;
    }
    center {
        workspaces;
    }
// A widget is a node named by its id: workspaces, cpu, gpu, ram.
// Any widget takes on-click="<command>", run when it is clicked, e.g. workspaces on-click="theme reload".
    end {
        cpu ;
        gpu ;
        ram;
    }
}

// The theme. mode is "auto" (follow the wallpaper), "dark" or "light".
// tuning is how strongly the wallpaper tints the UI: "off", "subtle", "balanced" or "vivid".
theme mode="dark" tuning="balanced"
"""

/** Joins lines so that the line numbers in the assertions are the ones of the file. */
private fun kdl(vararg lines: String): String = lines.joinToString("\n")

/** Parses with the real rust-core, which must succeed, then decodes the tree. */
private fun decode(text: String): ConfigResult {
    val event = parseKdlConfig(text, "test.kdl")
    assertIs<ConfigEvent.Loaded>(event)
    return decodeConfig(Json.decodeFromString<KdlTree>(event.tree))
}

private fun assertInvalid(text: String, line: Int) {
    val result = decode(text)
    assertIs<ConfigResult.Invalid>(result)
    assertTrue(result.message.startsWith("test.kdl:$line:"), "unexpected message: ${result.message}")
}

class ConfigDecoderTest {

    @Test
    fun exampleConfigDecodesToTheDefaults() {
        val result = decode(EXAMPLE)
        assertIs<ConfigResult.Ok>(result)
        assertEquals(defaultShellConfig(), result.config)
    }

    @Test
    fun emptyDocumentHasNoBarsAndTheDefaultTheme() {
        val result = decode("")
        assertIs<ConfigResult.Ok>(result)
        assertEquals(ShellConfig(), result.config)
        assertEquals(emptyList(), result.config.bars)
        assertEquals(ThemeConfig(), result.config.theme)
    }

    @Test
    fun themeModeAndTuningAreDecoded() {
        val result = decode(kdl("theme mode=\"light\" tuning=\"vivid\""))
        assertIs<ConfigResult.Ok>(result)
        assertEquals(ThemeConfig(ThemeMode.Light, ThemeTuning.Vivid), result.config.theme)
    }

    @Test
    fun widgetPropsBecomeParamsWithTheirJsonTypes() {
        val result = decode(
            kdl(
                "bar \"main\" {",
                "    end { ram display=\"percent\" count=3 flag=#true }",
                "}",
            ),
        )
        assertIs<ConfigResult.Ok>(result)
        val params = result.config.bars.single().end.single().params
        assertEquals(listOf("display", "count", "flag"), params.keys.toList())
        assertEquals(JsonPrimitive("percent"), params.getValue("display"))
        assertEquals(JsonPrimitive(3), params.getValue("count"))
        assertEquals(JsonPrimitive(true), params.getValue("flag"))
    }

    @Test
    fun barOutputIsEveryMonitorOneOrTheCompositorsChoice() {
        val result = decode(kdl("bar \"a\" output=\"*\"", "bar \"b\" output=\"DP-1\"", "bar \"c\""))
        assertIs<ConfigResult.Ok>(result)
        assertEquals(
            listOf(OutputTarget.All, OutputTarget.Named("DP-1"), OutputTarget.Default),
            result.config.bars.map { it.output },
        )
        assertInvalid(kdl("bar \"a\" output=\"\""), line = 1)
        assertInvalid(kdl("bar \"a\" output=1"), line = 1)
    }

    @Test
    fun anErrorNamesTheLayerItCameFrom() {
        val tree = KdlTree(
            file = "config.kdl",
            nodes = listOf(KdlNode(name = "theme", line = 4, file = "settings.kdl", props = JsonObject(mapOf("mode" to JsonPrimitive("pink"))))),
        )
        val result = decodeConfig(tree)
        assertIs<ConfigResult.Invalid>(result)
        assertTrue(result.message.startsWith("settings.kdl:4:"), result.message)
    }

    @Test
    fun barOrderIsPreserved() {
        val result = decode(kdl("bar \"second\"", "bar \"first\""))
        assertIs<ConfigResult.Ok>(result)
        assertEquals(listOf("second", "first"), result.config.bars.map { it.id })
    }

    @Test
    fun unknownTopLevelNodeIsAnError() {
        assertInvalid(kdl("theme", "foo"), line = 2)
    }

    @Test
    fun barWithoutIdIsAnError() {
        assertInvalid(kdl("", "bar {", "}"), line = 2)
    }

    @Test
    fun barIdThatIsNotAStringIsAnError() {
        assertInvalid(kdl("bar 1 {}"), line = 1)
    }

    @Test
    fun badBarPositionIsAnError() {
        assertInvalid(kdl("bar \"main\" position=\"left\""), line = 1)
    }

    @Test
    fun duplicateBarIdsAreAnError() {
        assertInvalid(kdl("bar \"a\"", "", "bar \"a\""), line = 3)
    }

    @Test
    fun unknownBarChildIsAnError() {
        assertInvalid(kdl("bar \"main\" {", "    tree { cpu }", "}"), line = 2)
    }

    @Test
    fun widgetWithAnArgumentIsAnError() {
        assertInvalid(kdl("bar \"main\" {", "    start { cpu \"x\" }", "}"), line = 2)
    }

    @Test
    fun badThemeModeIsAnError() {
        assertInvalid(kdl("theme mode=\"sepia\""), line = 1)
    }

    @Test
    fun themeGivenTwiceIsAnError() {
        assertInvalid(kdl("theme mode=\"dark\"", "theme mode=\"light\""), line = 2)
    }

    @Test
    fun onClickIsExtractedFromTheParams() {
        val result = decode(kdl("bar \"main\" {", "    end { cpu on-click=\"theme reload\" tooltip=\"cores\" }", "}"))
        assertIs<ConfigResult.Ok>(result)
        val entry = result.config.bars.single().end.single()
        assertEquals("theme reload", entry.onClick)
        assertEquals(listOf("tooltip"), entry.params.keys.toList())
    }

    @Test
    fun widgetWithoutOnClickHasNoCommand() {
        val result = decode(kdl("bar \"main\" {", "    end { cpu }", "}"))
        assertIs<ConfigResult.Ok>(result)
        assertEquals(null, result.config.bars.single().end.single().onClick)
    }

    @Test
    fun nonStringOnClickIsAnError() {
        assertInvalid(kdl("bar \"main\" {", "    end { cpu on-click=3 }", "}"), line = 2)
    }

    @Test
    fun kdlSyntaxErrorFailsInRustCore() {
        val event = parseKdlConfig(kdl("bar \"main\" {"), "test.kdl")
        assertIs<ConfigEvent.Failed>(event)
        assertTrue(event.message.contains("test.kdl:"), "unexpected message: ${event.message}")
    }
}

class ThemeConfigDecoderTest {
    private fun theme(text: String): ThemeConfig {
        val event = parseKdlConfig(text, "test.kdl")
        assertIs<ConfigEvent.Loaded>(event)
        val result = decodeConfig(Json.decodeFromString<KdlTree>(event.tree))
        assertIs<ConfigResult.Ok>(result, (result as? ConfigResult.Invalid)?.message)
        return result.config.theme
    }

    private fun invalid(text: String) {
        val event = parseKdlConfig(text, "test.kdl")
        assertIs<ConfigEvent.Loaded>(event)
        assertIs<ConfigResult.Invalid>(decodeConfig(Json.decodeFromString<KdlTree>(event.tree)))
    }

    @Test
    fun aThemeTakesASourceColoursAndOverrides() {
        val config = theme(
            "theme source=\"colors\" colors=\"#89b4fa f5c2e7\" {\n" +
                "    override background=\"#1e1e2e\" card-foreground=\"#cdd6f4\"\n" +
                "}",
        )
        assertEquals(ThemeSource.Colors, config.source)
        assertEquals(listOf(Color(0x89, 0xb4, 0xfa), Color(0xf5, 0xc2, 0xe7)), config.colors)
        assertEquals(mapOf("background" to Color(0x1e, 0x1e, 0x2e), "card-foreground" to Color(0xcd, 0xd6, 0xf4)), config.overrides)
        assertEquals(ThemeSource.Grayscale, theme("theme source=\"grayscale\"").source)
    }

    @Test
    fun badThemesAreRejected() {
        invalid("theme source=\"sepia\"")
        invalid("theme source=\"colors\"")
        invalid("theme source=\"colors\" colors=\"#zzz\"")
        invalid("theme {\n    override bakground=\"#000000\"\n}")
        invalid("theme {\n    shadows #true\n}")
    }
}
