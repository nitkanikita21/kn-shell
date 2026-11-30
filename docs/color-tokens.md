# Cheat sheet: colour tokens

A short answer to "which token do I take for which job". The canonical description is
[`docs/theme.md`](theme.md); the code is in `demo/shell-ui-kit/src/commonMain/kotlin/dev/knshell/uikit/theme/`
(the tokens and how colours are derived; the service and the wallpaper sources are in `demo/shell-app`).

## Who owns what

| Layer | File | Responsible for |
| --- | --- | --- |
| Rust `palette-core` | `palette-core/src/lib.rs` | reads the wallpaper → clusters (L/C/h/weight) + `suggested_hue`, `suggested_chroma`, `suggested_mode` |
| Kotlin `WallpaperPalette` | `demo/shell-ui-kit/.../theme/WallpaperPalette.kt` | the design input: `hue`, `familyChroma` (the maximum within the family), `secondHue`, `dominantLightness` |
| Kotlin `ThemeScale` | `demo/shell-ui-kit/.../theme/ThemeScale.kt` | palette + mode + `ThemeTuning` → 30 semantic tokens |
| Kotlin `ThemeTuning` | `demo/shell-ui-kit/.../theme/ThemeTuning.kt` | how visible the tint is: `tint`/`accent`/`lift`/caps/`secondHue` + presets |
| `ThemeService` | `demo/shell-app/.../feature/theme/ThemeService.kt` | `tokens`, `palette`, `mode`, `tuning` as `StateFlow`; `setMode()`, `setTuning()`, `reloadTheme()` |
| UI | anywhere | **only** reads tokens, never computes a colour itself |

The rule: `Color.oklch(...)`, `Color.hex(0x…)` or `Catppuccin.*` showing up in the UI is a bug of
layering. `Catppuccin` in `framework/.../Color.kt` exists only as a reference palette for the examples of
the library (`docs/bar-api.md`), not for the UI of the shell.

## Getting the tokens

```kotlin
// themeService: the ThemeService of the app, the one ShellTheme(themeService) { … } takes
val tokens by themeService.tokens.collectAsState()   // DesignTokens
val c = tokens.colors                                // ThemeTokens
Text("hi", color = c.foreground)

val palette by themeService.palette.collectAsState() // WallpaperPalette: h/h₂/family for diagnostics
val tuning by themeService.tuning.collectAsState()   // ThemeTuning: the current amount of tint
```

- `DesignTokens`: `colors`, `radius`, `spacing`, `typography`, `motion`, `icon`. The UI kit takes
  colours, radii, spacing and motion from `UTheme.tokens`.
- `DesignTokens.default()` is what holds before the first palette arrives (`WallpaperPalette.Achromatic`,
  that is neutral, with no invented colour).
- `DesignTokens.fromPalette(palette, isDark, tuning)` is what `ThemeService` does.
- `ThemeMode.Auto` follows the wallpaper, `Dark`/`Light` override it; `setMode()` and `setTuning()`
  recompute the tokens from the last palette without reading the wallpaper again.
- Without a hue (NaN from palette-core) → `NEUTRAL_HUE = 250f` in `WallpaperPalette.kt`.
- Tint: `ThemeTuning.presets` = `off`/`subtle`/`balanced`/`vivid`; `ThemeTuning.preset("vivid")` for a
  config or CLI. `tint = 0` gives a purely neutral UI.

## The 30 tokens

A pair `X` / `XForeground` always goes together: the `foreground` is the colour that reads **on** `X`.

| Token | What for | Example in the code |
| --- | --- | --- |
| `background` | the window itself, the base surface | `USurface` |
| `foreground` | main text and icons on `background` | the text of `USurface` |
| `card` | a raised surface: cards, panels | `UCard`, `UInput` |
| `cardForeground` | text on `card` | `UKbd` |
| `popover` | floating surfaces: menus, tooltips (equal to `card` for now) | `UPopupSurface`, `UModal`, `UToastCard` |
| `popoverForeground` | text on `popover` | the same |
| `primary` | the **brand** from the wallpaper: active tab, filled button, accent icon | `UButton` (Solid), the active tab |
| `primaryForeground` | text or icon on `primary` (equal to `background` in value) | text on it |
| `secondary` | the second surface step: inactive tab, well, progress track | the list of `UTabs` (Pill), the track of `UProgress` |
| `secondaryForeground` | text on `secondary` | — |
| `muted` | a subdued area (equal to `secondary` for now) | — |
| `mutedForeground` | secondary text: hints, captions, timestamps | descriptions, captions, inactive tabs |
| `accent` | a **hover/pressed wash**, NOT the brand | hover in menus and lists, `UAvatar`, `USkeleton` |
| `accentForeground` | text on `accent` | `UAvatar` |
| `destructive` | errors, deletion; red, tinted towards warm wallpapers (±12°) | `UColor.Error`, the border of an invalid field |
| `destructiveForeground` | text on `destructive` | text on it |
| `border` | a hairline between surfaces | borders of `UCard`, `UModal`, separators |
| `input` | the outline of input fields, a little stronger than `border` | outlines of fields, checkboxes, radios |
| `ring` | the focus ring | `uFocusRing()` |
| `success` / `successForeground` | it worked: the fill and the text on it | — |
| `warning` / `warningForeground` | needs attention | — |
| `info` / `infoForeground` | neutral information | — |
| `primaryText`, `errorText`, `successText`, `warningText`, `infoText` | the same colour as **text** on the background or on a light tint (outline, soft, ghost, link variants) | — |

Every pair with text and every `*Text` keeps a contrast of at least 4.5:1 with any wallpaper;
`ThemeContrastTest` in `demo/shell-ui-kit` checks it. That is why `destructiveForeground` is dark in the
dark theme (it equals `background`).

"—" means the token exists but the components of the kit do not take it. That is no reason to breed a
new token for your job: first check whether an existing one fits.

`ThemeTokens.entries()` returns all 30, the shadcn set first: the demo iterates its swatches with it, so
a new token cannot be added and forgotten in the demo.

## Traps

1. **`accent` ≠ `primary`.** `accent` is a hover fill (a step above `secondary`); the brand colour is
   `primary`. Paint the active tab or button with `primary`, the row under the pointer with `accent`.
2. **`muted` == `secondary`** in value in both modes. Do not build on a difference between them; the
   difference is only semantic.
3. **`primaryForeground` is `background`** in value. For text on `primary` write `primaryForeground`:
   the pair is obvious.
4. **`border`/`input` in dark are translucent and tinted** (L `0.62`/`0.68`, `alpha 0.22`/`0.28`). They
   lie *over* a surface, so they cannot be used as a `background`, and they cannot be expected to look
   the same on different surfaces. In light they are solid.
5. **`destructive` is red but not fixed**: hue 25°, pulled towards the wallpaper by 0.35, clamped to
   `±12°`, and only for warm hues (`|Δh| ≤ 90°`). Do not make it come entirely from the wallpaper: an
   error painted in a green accent stops reading as an error.
6. **Neutrals are built from `familyChroma`, not from `suggested_chroma`.** `suggested_chroma` is a
   weighted mean over the saturated clusters, so on contrasting wallpapers it drops to about 0.01 and
   the UI turns grey. `familyChroma` is the maximum chroma of the clusters in the family of the dominant
   hue (`±30°`); that one is 0.010…0.187 on real wallpapers. Do not replace it with pure grey "to be more
   neutral": there is `ThemeTuning.Off` for that.
7. **`primary` does not glow**: `chroma × PRIMARY_GAIN(2.5)`, capped at `0.18`; in light L = `0.55`
   (in dark `0.705`). Do not raise these numbers locally, only in `ThemeScale`.
8. **Dark surfaces hit the gamut, not `neutralCap`.** At L ≈ 0.16 sRGB allows only about 0.042 chroma
   for green (hue 126°) and about 0.051 for blue (253°). So all colours go through `Color.oklchFitted`
   (keeps L and h, trims chroma), and "make it more visible" means `tuning.lift`, not raising the cap: a
   cap above about 0.05 changes nothing by itself.
9. For text on an arbitrary colour compare `contrastRatio(text, colour.over(background))`, as the
   swatches of the demo do. For theme pairs take `XForeground`.
10. **A second hue is not always there.** `secondHue` exists only if the wallpaper has a cluster ≥ 40°
    from the dominant one with `c ≥ 0.02`. Do not invent a second hue "for beauty": monochrome
    wallpapers should give a monochrome UI.

## Recipes

```kotlin
// A card
Box(Modifier.fillWidth().radius(12).background(c.card).padding(16)) {
    Text("Title", color = c.cardForeground, modifier = Modifier.bold())
    Text("helper", size = 12, color = c.mutedForeground)
}

// A tab or pill: the active one is the brand, an inactive one the second step
Row(Modifier.radius(999, 999).background(if (active) c.primary else c.secondary)) {
    Text(name, color = if (active) c.primaryForeground else c.foreground)
}

// A list row with hover
Row(Modifier.hoverBackground(c.accent)) { /* content */ }

// Progress: the fill is primary, the track secondary
Row(Modifier.height(6).radius(999, 999).clipOverflow()) {
    Box(Modifier.width(190).fillHeight().background(c.primary))
    Box(Modifier.weight(1.0).fillHeight().background(c.secondary))
}

// A hairline
Modifier.background(c.card, borderWidth = 1, borderColor = c.border)
```

Animating a colour change: `background(..., transitionMs = …)`, `textColor(color, transitionMs = …)` or
`Icon(..., transitionMs = 180)`: the tween runs on the frame clock, with no recomposition per frame.

## Review checklist

- [ ] Not a single literal `Color` / `Catppuccin` in the UI of the shell.
- [ ] Every `X` background has its `XForeground` pair (or deliberately `foreground`).
- [ ] The brand accent is `primary`; hover is `accent`.
- [ ] A new token is added to `ThemeTokens` **and** to `entries()`, with its role explained in KDoc.
- [ ] A change of the derivation numbers is made only in `ThemeScale.kt` (+ `ThemeTuning` for the
      visibility of the tint), together with an update of `docs/theme.md`.
- [ ] No token uses `Color.oklch` directly, only `Color.oklchFitted` (otherwise the hue drifts when
      chroma does not fit sRGB).
