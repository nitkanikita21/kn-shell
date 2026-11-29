// ---------------------------------------------------------------------------
// What surrounds the kit's stories in the catalog, and what can be changed about it: the theme's
// mode, its accent and its corners. Goldens are recorded in the dark and in the light theme.
// ---------------------------------------------------------------------------

package stories.support

import dev.knshell.atlas.dsl.controls
import dev.knshell.compose.Color
import dev.knshell.compose.Modifier
import dev.knshell.compose.padding
import dev.knshell.uikit.theme.DesignTokens
import dev.knshell.uikit.theme.PaletteSwatch
import dev.knshell.uikit.theme.RadiusScale
import dev.knshell.uikit.theme.ThemeScale
import dev.knshell.uikit.theme.USurface
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.WallpaperPalette
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

private const val SAMPLE_HUE = 250f
private const val DEFAULT_RADIUS = 8

/** Below this chroma a colour counts as grey, and the theme stays neutral. */
private const val GREY = 0.02f

/** The accent of the hue [hue], at the strength the swatches are shown in. */
private fun accentOf(hue: Float): Color = Color.oklchFitted(0.7f, 0.14f, hue)

private val accents = listOf(SAMPLE_HUE, 150f, 300f, 20f, 80f).map(::accentOf) + Color.hex(0x8A8A8A)

/** A sample wallpaper, so that the catalog shows the kit tinted as a real shell would be. */
fun samplePalette(hue: Float = SAMPLE_HUE): WallpaperPalette = WallpaperPalette(
    hue = hue,
    chroma = 0.05f,
    swatches = listOf(PaletteSwatch(l = 0.5f, c = 0.09f, h = hue, weight = 1f)),
)

/** The wallpaper a theme with the accent [accent] would come from: its hue, or no colour at all. */
private fun paletteOf(accent: Color): WallpaperPalette {
    fun linear(channel: Int): Float {
        val value = channel / 255f
        return if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
    }
    val r = linear(accent.r)
    val g = linear(accent.g)
    val b = linear(accent.b)
    val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
    val greenRed = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
    val blueYellow = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
    if (hypot(greenRed, blueYellow) < GREY) return WallpaperPalette(hue = SAMPLE_HUE, chroma = 0f)
    val degrees = atan2(blueYellow, greenRed) * 180f / kotlin.math.PI.toFloat()
    // Whole degrees: a colour kept in eight bits a channel gives its hue back only roughly.
    return samplePalette((degrees.roundToInt() + 360).mod(360).toFloat())
}

/** The corners of the theme for the [radius] of an ordinary control. */
private fun radiusScale(radius: Int) = RadiusScale(sm = radius / 2, md = radius, lg = radius * 3 / 2, xl = radius * 2)

private fun tokens(isDark: Boolean, palette: WallpaperPalette, radius: Int): DesignTokens {
    val tokens = DesignTokens.default()
    return tokens.copy(
        colors = if (isDark) ThemeScale.dark(palette) else ThemeScale.light(palette),
        radius = radiusScale(radius),
        // Golden pictures must come to rest, so nothing in the catalog moves by itself.
        motion = tokens.motion.copy(animate = false),
    )
}

/** The theme of the catalog at its defaults, for a story that sets one of its own. */
fun sampleTokens(isDark: Boolean, hue: Float = SAMPLE_HUE): DesignTokens =
    tokens(isDark, samplePalette(hue), DEFAULT_RADIUS)

val kitControls = controls {
    section("Theme")
    val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
    val accent by color(
        "Accent",
        accentOf(SAMPLE_HUE),
        accents,
        hint = "The palette comes from the hue, as from a wallpaper. Grey gives a neutral theme.",
    )

    section("Form", "Applies to all components.")
    val radius by int("Corner radius", DEFAULT_RADIUS, 0..24, hint = "0 gives square corners")

    golden("Dark") { mode set "Dark" }
    golden("Light") { mode set "Light" }

    wrap { v, story ->
        UTheme(tokens(v[mode] == "Dark", paletteOf(v[accent]), v[radius])) {
            USurface(Modifier.padding(all = 16)) { story() }
        }
    }
}
