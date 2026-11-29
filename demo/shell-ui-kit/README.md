# shell-ui-kit

The UI kit of the example shell: a design system and 41 components on `framework` that follow the
WAI-ARIA patterns, with an API in the spirit of Nuxt UI. It is a part of the **example** (`demo/`), not
an API of the framework.

<picture>
  <source media="(prefers-color-scheme: light)" srcset="../../docs/images/components-light.png">
  <img alt="Components of the kit" src="../../docs/images/components-dark.png">
</picture>

Whole windows of a shell are put together from these components (the canvas “Shell windows” in the
catalog):

![Settings, quick settings, a system monitor and a player](../../docs/images/shell-windows.png)

## Using it

```kotlin
commonMain.dependencies { implementation(project(":demo:shell-ui-kit")) }
```

```kotlin
UTheme(tokens) {                         // at the root of every window
    OverlayHost(Modifier.expand()) {     // the layer for dialogs and toasts
        USurface(Modifier.expand().uToastShortcut(toaster)) {
            UButton("Save", onClick = { toaster.add(UToast("Saved", color = UColor.Success)) })
        }
        UToasterHost(toaster)
    }
}
```

`tokens` is `DesignTokens.default()`, `DesignTokens.fromPalette(palette, isDark, tuning)` or your own.
The theme can change at any moment: components, open popovers and dialogs included, move to the new
colours smoothly (`motion.themeMs`). `motion.animate = false` stops everything that moves by itself.

Defaults of components are set in the theme, slots on an instance:

```kotlin
UTheme(config = UThemeConfig(UButtonDefaults(variant = UVariant.Soft))) {
    UButton("Delete", onClick = ::delete, color = UColor.Error, ui = UButtonUi(base = Modifier.radius(999)))
}
```

## Components

| Category | Components |
|---|---|
| Element | `UButton`, `UBadge`, `UCard`, `USeparator`, `UKbd`, `UAvatar`, `UStat`, `USparkline`, `UTable` |
| Feedback | `UProgress`, `UMeter`, `USpinner`, `USkeleton`, `UAlert`, `UToastCard` + `UToaster` + `UToasterHost` |
| Form | `UInput`, `UTextarea`, `UNumberInput`, `UFormField`, `USettingGroup` + `USettingRow`, `UCheckbox`, `USwitch`, `URadioGroup`, `UToggle` + `UToggleTile`, `UToggleGroup`, `USlider`, `USelect`, `UCombobox`, `UCalendar` |
| Navigation | `UTabs`, `UAccordion`, `UListbox`, `UTree`, `UToolbar` |
| Overlays | `UTooltip`, `UPopover`, `UDropdownMenu` (with submenus), `UContextMenu`, `UModal`, `UDrawer`, `UCommandPalette` |

The keys and roles of each are in its KDoc and in the `docs(…)` of its story. The trigger of a menu,
popover or tooltip receives a `UTrigger`:
`{ t -> UButton("Menu", onClick = t.onClick, modifier = t.modifier) }`.

## Toasts in a bar

A layer-shell bar is too small for a stack of toasts and takes no keyboard by default. Keep the host in
a window of its own:
`barWindow(BarWindowSpec(layer = BarLayer.Overlay, keyboardMode = GTK_LAYER_SHELL_KEYBOARD_MODE_ON_DEMAND, …))`
with `UTheme` + `OverlayHost` + `UToasterHost` inside. The kit does not create such a window by itself.

## Catalog and checks

```bash
./gradlew :demo:shell-ui-kit:runAtlas              # the catalog; -Pstory=UButton/Keyboard
./gradlew :demo:shell-ui-kit:linuxX64Test          # logic and contrast
./gradlew :demo:shell-ui-kit:atlasGoldenCheck      # looks and play scripts, Dark and Light
./gradlew :demo:shell-ui-kit:linkAtlasDebugExecutableLinuxX64 && scripts/a11y-check.py   # AT-SPI
```

How to write components and stories: [CONTRIBUTING.md](CONTRIBUTING.md).

## Checking with a screen reader, by hand

`a11y-check.py` sees that roles, names and states reach AT-SPI. How it sounds is checked by a person:
start the catalog (`runAtlas`) in your session, switch Orca on (`orca`) and go through:

- [ ] `UTabs/Playground`: Orca names the tab list, the tab, “selected” and the position.
- [ ] `UCheckbox/States`: “check box”, the name, “checked / not checked / partially checked”.
- [ ] `USwitch/Playground`: “switch”, the state changes after Space.
- [ ] `URadioGroup/Playground`: the name of the group, the item, “selected”; arrows are announced.
- [ ] `USlider/Playground`: the value is announced while it changes.
- [ ] `USelect/Playground`: “combo box”, the current value; the items of the open list.
- [ ] `UFormField/States`: the name, the hint or error, “required”, “invalid entry”.
- [ ] `UDropdownMenu/Playground`: “menu”, the items, the checked item.
- [ ] `UModal/Playground`: title and description are read after opening; focus does not leave.
- [ ] `UToast/Stack`: a new message is announced by itself, an error at once; F8 moves the focus.
- [ ] `UProgress/Playground`: “progress bar” with percent.
- [ ] `UToggle/Playground`, `UToggleGroup/Playground`: “pressed”; in a group its name and the chosen segment.
- [ ] `UListbox/Playground`, `UTree/Playground`: the list and the item, in a tree the level and “expanded”.
- [ ] `UTable/Playground`, `UCalendar/Playground`: row and column; a day is named by its full date.
- [ ] `UCombobox/Playground`, `UCommandPalette/Open`: the item the arrows point at is announced.
- [ ] `UNumberInput/Playground`, `UMeter/Playground`: value and limits.
- [ ] `UContextMenu/Playground`, `UDrawer/Playground`: the menu from the keyboard; focus stays in the panel.

## Known limits

- The `loading` indicator of a button does not spin; `USpinner` is there for spinning.
- `UAvatar` and the picture of a toast take local files only.
- Built-in texts (“Close”, “Send”) are English; change them through the `Defaults` of a component.
- `UCommandPalette` and `UCombobox` do not scroll the list to the highlighted item: the framework cannot
  scroll to a widget.
- `UTable` has no sorting, `UTree` and `UListbox` no multiple selection.
- `UDrawer` appears without animation and is rounded on all sides.
- There is no form validation.
