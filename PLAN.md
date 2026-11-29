# Plan: colour tokens derived from the wallpaper

**Status:** ready for review
**Modules:** `shell-app` (theme), `framework` (Color), docs

## Context

**The problem.** Only one brand accent is taken from the wallpaper today. `ThemeScale` builds every
surface from fixed lightness and almost zero chroma (`NEUTRAL_CHROMA = 0.008`), so the shell is a
black-and-white UI with one coloured button. `destructive` is fixed altogether (hue 25/27).

**The goal.** Every token that carries colour should come from the wallpaper: the hue (two hues, the
main one and a second from the palette), the chroma of surfaces, a little lightness, and even the
semantic `destructive`.

## Decisions (agreed with the user)

- Tint level: **B medium** (`neutral_gain 0.90`, cap `0.055`), not A or C.
- **Everything** is tinted, the window `background` included (not only card/secondary).
- Light mode is tinted too: `background` is not pure white but lightly coloured (`#eaf8d8` for green
  wallpapers, `#f2efff` for violet ones).
- `lightness` is slightly adaptive (the L of the dominant cluster shifts surfaces within ±0.018).
- The second hue of the palette goes to `secondary`/`muted`/`accent`/`ring`.
- `destructive` is red, tinted by up to ±12° towards the wallpaper's hue.
- How visible the accent is **is tuned by parameters** (item 6): the default is B medium, but the
  strength can change without rewriting `ThemeScale`.

## What there is now (facts)

| What | Where | Value |
| --- | --- | --- |
| neutrals | `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/ThemeScale.kt:22-26` | `NEUTRAL_CHROMA = 0.008f`, `TINT_CHROMA = 0.016f` |
| brand | `ThemeScale.kt:29-32` | `chroma * PRIMARY_GAIN(2.5)`, cap `0.18`; L `0.705` (dark) / `0.55` (light) |
| dark surfaces | `ThemeScale.kt:32-59` | background L `0.145`, card `0.205`, secondary/muted `0.269`, accent `0.371` |
| light surfaces | `ThemeScale.kt:63-90` | background `0.985`, card `1.0`, secondary/muted `0.955`, accent `0.93` |
| `destructive` | `ThemeScale.kt:50,80` | `oklch(0.704, 0.191, 25)` dark / `oklch(0.577, 0.245, 27)` light |
| border/input dark | `ThemeScale.kt:53-54` | white, alpha `0.10` / `0.15` |
| palette | `palette-core/src/lib.rs:158-171` | `colors[]` (k=6, `min_weight=0.03`, sorted by weight), `suggested_hue` (circular weighted mean), `suggested_chroma`, `suggested_mode` |
| DTO | `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/palette/PaletteDto.kt:7-23` | `colors` already reach Kotlin (`ColorJson.l/c/h/weight`) but are not used |
| service | `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/ThemeService.kt:41-69` | keeps only `paletteHue`, `paletteChroma`, `paletteSuggestsDark` |
| API | `ThemeModels.kt:24-33` | `DesignTokens.fromPalette(hue, chroma, isDark)` |

**The key fact:** `suggested_chroma` is a weighted mean over the chromatic clusters, so it is small even
for saturated wallpapers (our 6 wallpapers: 0.008…0.092). Multiplying by it leaves surfaces almost grey.
So the tint is based on the **family chroma**: the maximum chroma of a cluster in the family of the
dominant hue (|Δh| ≤ 30°): 0.010…0.187 on the same wallpapers.

## Examples (generated from real wallpapers)

A script repeats `palette-core` (k=8/6, `max_dim=64`, `min_weight=0.03`, OKLab k-means) and the formulas
below; the render is in `/tmp/kn-palette-mock/` (not in the repo, `git` does not touch it):

- `1__variants.png`, `wallhaven-6l2rk7__variants.png`, `wallhaven-jevdow__variants.png`,
  `wallhaven-k8kgz1__variants.png`, `wallhaven-yxy8zk__variants.png`, `wallpaper__variants.png`:
  each wallpaper × 3 variants (A subtle / B medium / C strong).
- `*__light.png` (yxy8zk, jevdow, 1.jpg): light mode forced.
- `_all_tokens.png`: all 19 tokens with hex for 6 wallpapers × 3 variants.
- `tokens.json`: the numbers (l, c, h, hex) of every token.

Observations from the renders:

- All 6 wallpapers give `suggested_mode = dark`, so dark is the main case.
- `wallhaven-6l2rk7` → bg `#000e22`, card `#051b33`; `jevdow` (green) → `#091000` / `#131e00`;
  `yxy8zk` (violet) → `#0f0722` / `#1c1330`; `wallpaper.png` → `#080a24` / `#131733`.
- `1.jpg` is almost monochrome (family chroma 0.021) → it stays almost black; that is honest, not a bug.
- A second hue (≥ 40° from the dominant one) exists only in `k8kgz1` (green 104° over blue 229°) and
  `1.jpg` (301° over 252°).
- Light mode: `background` stays almost white, while `secondary`/`accent`/`ring` are noticeably tinted.

## Approach

### 1. `WallpaperPalette`: the input of the theme instead of two numbers

A new file `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/WallpaperPalette.kt`:

```kotlin
data class PaletteSwatch(val l: Float, val c: Float, val h: Float?, val weight: Float)

data class WallpaperPalette(
    val hue: Float,          // suggested_hue or NEUTRAL_HUE (250f)
    val chroma: Float,       // suggested_chroma
    val swatches: List<PaletteSwatch>,
) {
    /** The maximum chroma of a cluster in the family of the dominant hue (|Δh| ≤ 30°). */
    val familyChroma: Float
    /** The hue of the heaviest cluster that differs from the main one by ≥ 40° (or null). */
    val secondHue: Float?
}
```

`familyChroma` is "how saturated this hue gets on this wallpaper". It does not depend on area, so it does
not drown in grey, but it does not invent a colour the wallpaper does not have either.

`ThemeService` maps `PaletteJson` → `WallpaperPalette` once and keeps it for `setMode()` (instead of
`paletteHue`/`paletteChroma`). `DesignTokens.fromPalette(palette, isDark)`.

### 2. Tinting surfaces (the B medium model, approved)

```
family   = palette.familyChroma                       // 0…0.19
neutralC = clamp(family * 0.90, floor 0.015, cap 0.055)
secondC  = clamp(family2 * 0.90 * 1.25, floor, 0.0715)   // family2: the family of the second hue
tintC    = clamp(family * 1.10, neutralC * 1.5, cap 0.070)  // accent, ring, mutedForeground
brand    = clamp(max(chroma, family * 0.8) * 2.5, 0, 0.18)  // the logic is unchanged
```

- `background`, `card`: `neutralC` in the main hue.
- `secondary`, `muted`: `secondC` in the second hue (if there is one, else the main one).
- `accent` (hover wash): `tintC`; it has to read as a colour, not as grey.
- `ring`: `tintC * 1.8`, cap `0.13`: the focus ring is the most saturated element after `primary`.
- `mutedForeground`: `tintC`, but no more than `0.05`, so that text is not "painted".
- `border`/`input` (dark): stay translucent but tinted: `neutralC * 1.4/1.6`, alpha `0.22 / 0.28` (white
  0.10/0.15 now). In light, solid `neutralC`.
- An achromatic wallpaper (`family == 0`) → `neutralC = tintC = 0`, a truly neutral UI with no invented
  colour.

Light mode (the same family, other coefficients; the background is tinted too):

```
background.L = 0.975 - 0.013 + pull * 0.12,  C = neutralC * 0.80
card.L       = 0.998 - 0.006,                C = neutralC * 0.45
secondary.L  = 0.945 - 0.020 + pull * 0.15,  C = secondC * 1.05
accent.L     = 0.915 - 0.011,                C = tintC   * 0.95
```

Checked by rendering: `jevdow` → bg `#eaf8d8`, card `#fafff3`, secondary `#e7f6d3`, accent `#d4e8b8`;
`yxy8zk` → bg `#f2efff`, card `#fdfcff`, accent `#e1d9ff`. The card stays almost white, so text on it
reads the same as now.

### 3. Lightness: slightly adaptive

```
pull = clamp((dominantL - 0.5) * 0.036, -0.018, 0.018)   // L of the dominant cluster
lift = +0.022  (dark) / -0.020 (light)                   // so that chroma shows at low L
background.L = 0.145 + lift + pull * 0.6
card.L       = 0.205 + lift * 0.9 + pull * 0.7
secondary.L  = 0.269 + lift * 1.1 + pull * 0.8
accent.L     = 0.371 + lift * 1.3 + pull
```

The band around the base L values is fixed, so a "very dark" wallpaper does not sink the UI into black,
and a light one does not make surfaces unreadable.

### 4. `destructive`: red, tinted

```
delta = shortestSignedAngle(wallHue, 25°)
pull  = 0 if |delta| > 90° else 0.35 * delta           // cold wallpapers do not move error
hDest = 25° + clamp(pull, -12°, +12°)
cDest = clamp(chroma * 1.5, 0.15, 0.21)   (dark)  /  clamp(chroma * 1.6, 0.17, 0.245) (light)
```

So `destructive` stays in the red zone (a shift of ≤ 12°) but does not look like a foreign element.

### 5. Gamut fitting

At L ≈ 0.16 and high chroma many OKLCH colours are outside sRGB, and `Color.oklch` clamps the channels
one by one, which shifts the hue and kills saturation (worst for green). We add to
`framework/src/nativeMain/kotlin/dev/knshell/compose/Color.kt`:

```kotlin
fun Color.Companion.oklchFitted(l: Float, c: Float, h: Float, alpha: Float = 1f): Color
// binary search for the maximum chroma that stays within [0,1] in every linear channel
```

and `ThemeScale` creates all colours through it. `Color.oklch` stays untouched (compatibility).

### 6. Tuning how visible the accent is (parameters, not constants)

The built-in `neutral_gain 0.90 / tint_gain 1.10 / cap 0.055` are only the **default**. So that "make it
more colourful" does not mean editing `ThemeScale`, all derivation numbers are gathered into one value
object:

```kotlin
// shell-app/.../theme/ThemeTuning.kt
data class ThemeTuning(
    /** Multiplier of the chroma of surfaces (0 = an ordinary black-and-white UI). */
    val tint: Float = 1f,              // 0f..2f, default 1f == B medium
    /** Multiplier of the chroma of primary/ring: the accent "glows", surfaces do not. */
    val accent: Float = 1f,            // 0f..2f
    /** Lift of the lightness of surfaces. In dark it is the main lever: the sRGB gamut limits chroma. */
    val lift: Float = 0.022f,          // 0f..0.05f
    /** Chroma caps, so that a saturated wallpaper does not make the UI look "plastic". */
    val neutralCap: Float = 0.055f,
    val accentCap: Float = 0.070f,
    /** Pull secondary/accent into the second hue of the palette (0 = everything in the main hue). */
    val secondHue: Float = 1f,         // 0f..1f
) {
    companion object {
        val Balanced = ThemeTuning()
        val Off = ThemeTuning(tint = 0f)                                              // the old look
        val Subtle = ThemeTuning(tint = 0.55f, accent = 0.85f, neutralCap = 0.030f)    // ≈ the former A
        val Vivid = ThemeTuning(tint = 1.55f, accent = 1.35f, lift = 0.045f,
                                neutralCap = 0.090f, accentCap = 0.100f)
        fun preset(name: String): ThemeTuning?
    }
}
```

`ThemeScale.dark(palette, tuning)` / `light(palette, tuning)` multiply `neutralC`/`tintC`/`brand` by
`tuning.tint`/`tuning.accent`, clamp to `neutralCap`/`accentCap` and add `tuning.lift` to L instead of
the constant `SURFACE_LIFT`. `DesignTokens.fromPalette(palette, isDark, tuning)` has
`tuning = ThemeTuning.Balanced` by default, so existing calls do not break.

**Why the tuning has `lift` and not only `tint`.** In dark, surfaces live at L ≈ 0.15–0.23, and the sRGB
gamut limits chroma hard there (`fit_chroma` measured for our hues):

| wallpaper hue | maxC @ L 0.14 | @ L 0.167 | @ L 0.24 | @ L 0.30 |
| --- | --- | --- | --- | --- |
| 126° (`jevdow`, green) | 0.035 | 0.042 | 0.060 | 0.075 |
| 253° (`6l2rk7`, blue) | 0.043 | 0.051 | 0.073 | 0.091 |
| 295° (`yxy8zk`, violet) | 0.076 | 0.090 | 0.130 | 0.162 |

So `neutralCap 0.055` already hits the wall for green and blue in dark: past about 1.0 the `tint` slider
changes nothing. That is why `lift` raises L together with chroma, otherwise "make it more visible" works
only on violet or light wallpapers. This goes into the KDoc of `ThemeTuning`, so that the next reader
does not look for a bug in `tint`.

Control channel:

- `ThemeService.setTuning(tuning: ThemeTuning)` derives again from the cached palette, like `setMode()`
  (`ThemeService.kt:49`), without running `palette-core` again.
- There is **no** persistence: the repo has no config loader (`ThemeMode` lives only in memory too). So
  this time the visibility of the accent is a runtime API plus a slider in the demo; saving to
  `~/.config/kn-shell/theme.toml` is a separate follow-up, so as not to drag a config layer into this
  change.
- Live tuning in the demo: `shell-app/.../ui/test.ui.kt`: a `tint` slider 0…2 + the presets
  `Off/Subtle/Balanced/Vivid`, next to a `hue/family` line (see Files to modify). It is both a test bench
  and a way to find a better default on real wallpapers.

Reference points (dark, `jevdow`, surface L 0.167 / card 0.225): `Off` → `#0f0f0f`/`#1c1c1c` (as now,
grey), `Subtle` → `#0b1104`/`#191e10`, `Balanced` → `#0a1200`/`#162004`, `Vivid` (lift 0.045) →
`#0e1700`/`#192501`. **Invariant:** tuning changes only the chroma and L of surfaces; the hue stays the
same (that is what we check in the status line of the demo).

## Files to modify

| File | Change |
| --- | --- |
| `framework/src/nativeMain/kotlin/dev/knshell/compose/Color.kt` | `Color.Companion.oklchFitted` (gamut-aware) |
| `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/WallpaperPalette.kt` | new: `PaletteSwatch`, `WallpaperPalette`, `familyChroma`, `secondHue` |
| `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/ThemeTuning.kt` | new: `ThemeTuning`, presets `Off/Subtle/Balanced/Vivid` |
| `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/ThemeScale.kt` | the new derivation (items 2–4), parameters from `ThemeTuning` instead of constants |
| `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/ThemeModels.kt` | `fromPalette(palette, isDark)`, `default()`/`fallback` |
| `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/theme/ThemeService.kt` | map `PaletteJson` → `WallpaperPalette`, keep it for `setMode`; `setTuning()` + `StateFlow<ThemeTuning>` |
| `shell-app/src/linuxX64Main/kotlin/dev/knshell/app/ui/test.ui.kt` | `hue/secondHue/familyChroma` in the status line; a `tint` slider 0…2 + presets `Off/Subtle/Balanced/Vivid` |
| `docs/theme.md` | update "Derivation rules", a `ThemeTuning` table (what it multiplies, limits, presets) and the family chroma rule |
| `docs/color-tokens.md` | rewrite traps #5/#6/#7: `destructive` is tinted, neutrals are tinted, `secondHue` |

Rust (`palette-core`) **does not change**: all clusters already reach Kotlin.

## Reuse

- `PaletteJson.colors` / `ColorJson` (`palette/PaletteDto.kt`): the source of clusters, parsing is there.
- `dev.knshell.compose.Color.oklch`: the same OKLab→linear sRGB matrix, `oklchFitted` is built on it
  (without duplicating constants).
- `ThemeTokens.entries()`: the swatches of the demo pick up new colours automatically.
- `ThemeService.setMode()`: already derives again from the cached palette; only `WallpaperPalette` needs
  caching.
- `NEUTRAL_HUE = 250f` (`ThemeService.kt:34`): stays the fallback for achromatic wallpapers.

## Steps

- [x] `Color.oklchFitted` + a short test in `framework/src/nativeTest` (round trip: a fitted colour never
      leaves the gamut, the hue does not change).
- [x] `WallpaperPalette` + `familyChroma`/`secondHue`, with KDoc on why family and not mean chroma.
- [x] `ThemeTuning` (item 6) + presets `Off/Subtle/Balanced/Vivid`;
      `ThemeScale.dark/light(palette, tuning)` with the multipliers `tint`/`accent`, the caps
      `neutralCap`/`accentCap` and `tuning.lift` instead of `SURFACE_LIFT`; the other constants
      (`LIGHTNESS_PULL`, `SECOND_HUE_MIN_DELTA`, `DESTRUCTIVE_PULL`) are private consts in `ThemeScale`.
- [x] `ThemeModels.fromPalette(palette, isDark)`; `default()` is `WallpaperPalette.achromatic`.
- [x] `ThemeService`: map the DTO, cache `WallpaperPalette`, `setTuning()` + `tuning: StateFlow`.
- [x] `test.ui.kt`: a status line with hue/h₂/family, a `tint` slider + presets: tuning without restart.
- [x] `docs/theme.md`, `docs/color-tokens.md`.
- [x] Run the render script on the 6 wallpapers again and compare with the final numbers of Kotlin.

## Verification

- [x] `./gradlew :shell-app:linkDebugExecutableLinuxX64 --console=plain`: compilation (what
      `scripts/dev.sh:113` does).
- [x] `./gradlew :framework:linuxX64Test`: the new gamut fitting test.
- [x] `./scripts/run.sh` on each of the 6 wallpapers (`~/Pictures/wallpapers`), a screenshot of the demo
      tab:
      - surfaces are not black, yet text reads (contrast of `foreground`/`mutedForeground`);
      - the `accent` hover is visible as a colour, `primary` does not "glow";
      - `k8kgz1`: secondary is in a different hue than primary;
      - `1.jpg`: almost neutral, no invented colour.
- [x] Light mode (`ThemeMode.Light`): `background` almost white, `secondary`/`accent` tinted,
      `destructive` reads.
- [x] `awww img <other>` → the shell repaints without a restart.
- [x] The `tint` slider: `0` gives exactly the former neutral look (the `NEUTRAL_CHROMA` level), `1` is B
      medium, `2` saturated surfaces; while the slider moves **the hex changes only by chroma**: hue and L
      in the status line do not jump.

## Expected values (B medium, dark, from the renders)

| Wallpaper | h | h₂ | background | card | primary | secondary | accent |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `1.jpg` | 254° | — | `#080e15` | `#141a22` | `#8ca2be` | `#232b35` | `#3b4653` |
| `wallhaven-6l2rk7.jpg` | 253° | — | `#000e22` | `#051b33` | `#64a4ec` | `#0c2b4c` | `#28476a` |
| `wallhaven-jevdow.png` | 126° | — | `#091000` | `#131e00` | `#88b03c` | `#213001` | `#3b4c20` |
| `wallhaven-k8kgz1.jpg` | 229° | 104° | `#070f13` | `#131c20` | `#93a3aa` | `#2d2b15` | `#39484f` |
| `wallhaven-yxy8zk.jpg` | 295° | — | `#0f0722` | `#1c1330` | `#a987fe` | `#2c2149` | `#473c65` |
| `wallpaper.png` | 275° | — | `#080a24` | `#131733` | `#8998f0` | `#20264d` | `#3a416a` |

These numbers are a reference for checking by hand after the implementation: if Kotlin gives another hex,
the difference is in the derivation (not in the render script).
