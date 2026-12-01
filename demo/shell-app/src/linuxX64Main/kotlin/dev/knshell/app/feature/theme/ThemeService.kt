package dev.knshell.app.feature.theme

import dev.knshell.app.core.AppScope
import dev.knshell.app.core.config.ConfigService
import dev.knshell.app.core.config.ThemeSource
import dev.knshell.app.feature.theme.palette.PaletteClient
import dev.knshell.app.feature.theme.palette.PaletteJson
import dev.knshell.compose.Color
import dev.knshell.uikit.theme.DesignTokens
import dev.knshell.uikit.theme.NEUTRAL_HUE
import dev.knshell.uikit.theme.PaletteSwatch
import dev.knshell.uikit.theme.ThemeMode
import dev.knshell.uikit.theme.ThemeTuning
import dev.knshell.uikit.theme.WallpaperPalette
import dev.knshell.uikit.theme.with
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** How often the active wallpaper is re-read (ms). */
private const val WALLPAPER_POLL_MS = 3_000L

interface ThemeService {

    /** Starts following the wallpaper and the config; runs for the rest of the process. Idempotent. */
    fun start()

    val tokens: StateFlow<DesignTokens>

    /**
     * The wallpaper palette the tokens were derived from — exposed for the settings UI, which
     * shows *why* the theme looks the way it does (dominant hue, second hue, family chroma).
     */
    val palette: StateFlow<WallpaperPalette>

    /** Who picks the dark/light scale: the palette ([ThemeMode.Auto]) or the user. */
    val mode: StateFlow<ThemeMode>

    /** How strongly the wallpaper is allowed to colour the UI. */
    val tuning: StateFlow<ThemeTuning>

    suspend fun reloadTheme()

    /**
     * Overrides the mode. Re-derives the tokens from the last palette, so switching does not
     * have to re-read the wallpaper (and works before the first palette arrives, too).
     */
    fun setMode(mode: ThemeMode)

    /** Changes how loud the tint is; re-derives from the cached palette, without a re-read. */
    fun setTuning(tuning: ThemeTuning)
}

/**
 * Everything the tokens are derived from, held in one value so that a change to any of it is a single
 * atomic update and every derived flow sees a consistent snapshot.
 */
private data class ThemeInputs(
    val palette: WallpaperPalette,
    /** The palette's guess at dark/light; used only when [mode] is [ThemeMode.Auto]. */
    val paletteSuggestsDark: Boolean,
    val mode: ThemeMode,
    val tuning: ThemeTuning,
    val source: ThemeSource = ThemeSource.Wallpaper,
    val colors: List<Color> = emptyList(),
    val overrides: Map<String, Color> = emptyMap(),
) {
    /** The mode the user asked for, or the palette's guess when they did not ask; dark without a wallpaper. */
    fun resolveDark(): Boolean = when (mode) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.Auto -> source != ThemeSource.Wallpaper || paletteSuggestsDark
    }

    /** The tokens of the source, with the tokens the config sets by hand over them. */
    fun tokens(): DesignTokens {
        val base = when (source) {
            ThemeSource.Wallpaper -> DesignTokens.fromPalette(palette, resolveDark(), tuning)
            ThemeSource.Grayscale -> DesignTokens.fromPalette(WallpaperPalette.Achromatic, resolveDark(), tuning.copy(tint = 0f, accent = 0f))
            ThemeSource.Colors -> DesignTokens.fromPalette(WallpaperPalette.fromColors(colors), resolveDark(), tuning)
        }
        if (overrides.isEmpty()) return base
        return base.copy(colors = overrides.entries.fold(base.colors) { tokens, (name, color) -> tokens.with(name, color) ?: tokens })
    }
}

class ThemeServiceImpl(
    private val json: Json,
    private val wallpaperSource: WallpaperSource,
    private val scope: AppScope,
    private val config: ConfigService,
) : ThemeService {

    // The single source of truth. Every write is an `update {}` (a compare-and-set loop), so no two
    // writers can interleave a read and a write, and the derived flows below never disagree.
    private val inputs = MutableStateFlow(
        ThemeInputs(
            palette = WallpaperPalette.Achromatic,
            paletteSuggestsDark = true,
            mode = ThemeMode.Auto,
            tuning = ThemeTuning.Balanced,
        ),
    )

    // Read-only views derived from [inputs]. Each one is computed from a single snapshot, so a
    // re-derivation can never publish tokens built from a stale mix of palette, mode and tuning.
    private val initial = inputs.value

    override val tokens: StateFlow<DesignTokens> = inputs
        .map { it.tokens() }
        .stateIn(scope, SharingStarted.Eagerly, initial.tokens())
    override val palette: StateFlow<WallpaperPalette> = inputs
        .map { it.palette }
        .stateIn(scope, SharingStarted.Eagerly, initial.palette)
    override val mode: StateFlow<ThemeMode> = inputs
        .map { it.mode }
        .stateIn(scope, SharingStarted.Eagerly, initial.mode)
    override val tuning: StateFlow<ThemeTuning> = inputs
        .map { it.tuning }
        .stateIn(scope, SharingStarted.Eagerly, initial.tuning)

    private var job: Job? = null

    /**
     * Keeps the theme fed from the active wallpaper, on [scope].
     *
     * Two jobs in one loop: the first reload is the startup load (before it the tokens are the
     * achromatic default), and the 3 s poll is what repaints the shell when the wallpaper changes.
     * `awww` has no change event to subscribe to, and reading a 64 px thumbnail every three seconds
     * is cheaper than holding an IPC connection open just for this.
     *
     * Idempotent: a second call does nothing. The loop runs once for the whole process, so the
     * wallpaper is extracted once per tick however many windows show the theme.
     */
    override fun start() {
        if (job != null) return
        // The theme section of the config drives the mode and the tuning, for as long as the process lives.
        scope.launch {
            config.config.map { it.theme }.distinctUntilChanged().collect { theme ->
                inputs.update {
                    it.copy(mode = theme.mode, tuning = theme.tuning, source = theme.source, colors = theme.colors, overrides = theme.overrides)
                }
            }
        }
        job = scope.launch {
            while (isActive) {
                try {
                    // Only a theme from the wallpaper needs the wallpaper read.
                    if (inputs.value.source == ThemeSource.Wallpaper) reloadTheme()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("[theme] reload failed: ${e.message}")
                }
                delay(WALLPAPER_POLL_MS)
            }
        }
    }

    override fun setMode(mode: ThemeMode) {
        inputs.update { it.copy(mode = mode) }
    }

    override fun setTuning(tuning: ThemeTuning) {
        inputs.update { it.copy(tuning = tuning) }
    }

    override suspend fun reloadTheme() {
        val imagePath = wallpaperSource.query() ?: return
        val rawJson = withContext(Dispatchers.IO) { PaletteClient.extractSync(imagePath) } ?: return
        val paletteJson = json.decodeFromString<PaletteJson>(rawJson)
        val palette = paletteJson.toWallpaperPalette()
        val suggestsDark = paletteJson.suggestedMode == "dark"
        inputs.update { it.copy(palette = palette, paletteSuggestsDark = suggestsDark) }
    }
}

/**
 * palette-core's reply → the theme's design input.
 *
 * The clusters are the part that used to be dropped on the floor: `suggested_chroma` is a mean
 * and cannot say *how* saturated the wallpaper's own hue gets, nor whether a second hue family
 * is present. Keeping the clusters costs nothing (they are already in the JSON) and is what lets
 * the surfaces carry a real tint.
 */
internal fun PaletteJson.toWallpaperPalette(): WallpaperPalette = WallpaperPalette(
    hue = suggestedHue?.takeUnless { it.isNaN() } ?: NEUTRAL_HUE,
    chroma = if (suggestedChroma.isNaN()) 0f else suggestedChroma,
    swatches = colors.map { PaletteSwatch(l = it.l, c = it.c, h = it.h, weight = it.weight) },
)
