package dev.knshell.app.feature.theme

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
            assertEquals(ThemeMode.Light, service.mode.value)
            assertEquals(ThemeTuning.Off, service.tuning.value)
        } finally {
            scope.coroutineContext[Job]?.cancel()
        }
    }
}
