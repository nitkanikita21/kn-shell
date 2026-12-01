package dev.knshell.app.feature.theme

import kotlin.test.assertTrue
import dev.knshell.compose.Color
import dev.knshell.app.core.config.ThemeSource
import dev.knshell.app.core.config.ThemeConfig
import dev.knshell.app.core.AppScope
import dev.knshell.app.core.config.StaticConfigService
import dev.knshell.app.core.config.defaultShellConfig
import dev.knshell.uikit.theme.DesignTokens
import dev.knshell.uikit.theme.ThemeMode
import dev.knshell.uikit.theme.ThemeTuning
import dev.knshell.uikit.theme.WallpaperPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SETTLE_TIMEOUT_MS = 5_000L

class ThemeServiceTest {

    /** No wallpaper: the service keeps its achromatic palette, so only mode and tuning drive the tokens. */
    private val noWallpaper = WallpaperSource { null }

    @Test
    fun modeAndTuningChangesSettleOnTokensOfTheLatestInputs() = runBlocking {
        val scope = AppScope()
        try {
            val service = ThemeServiceImpl(
                json = Json { ignoreUnknownKeys = true },
                wallpaperSource = noWallpaper,
                scope = scope,
                config = StaticConfigService(defaultShellConfig()),
            )

            service.setMode(ThemeMode.Light)
            service.setTuning(ThemeTuning.Off)

            val expected = DesignTokens.fromPalette(WallpaperPalette.Achromatic, false, ThemeTuning.Off)
            val settled = withTimeout(SETTLE_TIMEOUT_MS) { service.tokens.first { it == expected } }
            assertEquals(expected, settled)
            // mode and tuning are flows of their own, derived on another thread: they settle too, maybe later.
            assertEquals(ThemeMode.Light, withTimeout(SETTLE_TIMEOUT_MS) { service.mode.first { it == ThemeMode.Light } })
            assertEquals(ThemeTuning.Off, withTimeout(SETTLE_TIMEOUT_MS) { service.tuning.first { it == ThemeTuning.Off } })
        } finally {
            scope.coroutineContext[Job]?.cancel()
        }
    }

    @Test
    fun aGrayscaleThemeHasNoColourAndOverridesWin() = runBlocking {
        val scope = AppScope()
        try {
            val config = defaultShellConfig().copy(
                theme = ThemeConfig(source = ThemeSource.Grayscale, overrides = mapOf("background" to Color(1, 2, 3))),
            )
            val service = ThemeServiceImpl(
                json = Json { ignoreUnknownKeys = true },
                wallpaperSource = noWallpaper,
                scope = scope,
                config = StaticConfigService(config),
            )
            service.start()
            val tokens = withTimeout(SETTLE_TIMEOUT_MS) { service.tokens.first { it.colors.background == Color(1, 2, 3) } }
            val primary = tokens.colors.primary
            assertTrue(maxOf(primary.r, primary.g, primary.b) - minOf(primary.r, primary.g, primary.b) <= 2, "primary $primary is grey")
        } finally {
            scope.coroutineContext[Job]?.cancel()
        }
    }
}
