# Writing `shell-ui-kit` components

References to copy from: [`UButton`](src/commonMain/kotlin/dev/knshell/uikit/components/element/UButton.kt)
(simple), [`UTabs`](src/commonMain/kotlin/dev/knshell/uikit/components/navigation/UTabs.kt)
(keyboard with roving focus), [`UModal`](src/commonMain/kotlin/dev/knshell/uikit/components/overlays/UModal.kt)
(a layer over the window and focus). Their stories are in `src/linuxX64Atlas/kotlin/stories/`.

The looks, API signature, ARIA role and key table of each component are in
[`mockup/index.html`](mockup/index.html) (the array `C` in `<script>`; the page is in Ukrainian). It
specifies the first components; those added later are described by their KDoc and stories.

## Where things are

```
src/commonMain/kotlin/dev/knshell/uikit/
├── theme/        tokens, UTheme, UThemeConfig, USurface
├── core/         UColor, UVariant, USize, UAction; variant colours, sizes, uFill/uFont/…
├── a11y/         uRovingItem, UTypeahead, uFieldControl
├── overlay/      UPopupSurface, toPopupSide/toPopupAlign
└── components/<element|feedback|form|navigation|overlays>/U<Name>.kt
src/linuxX64Atlas/kotlin/stories/<the same category>/U<Name>Stories.kt
```

One component is one file, together with its `U<Name>Ui` and `U<Name>Defaults`. Dependencies go one
way only: `theme → core → a11y / overlay → components`. Components use each other only through their
public API.

## API rules

```kotlin
data class UBadgeUi(val base: Modifier = Modifier, val label: Modifier = Modifier)

data class UBadgeDefaults(
    val color: UColor = UColor.Primary,
    val variant: UVariant = UVariant.Soft,
    val size: USize = USize.Md,
    val ui: UBadgeUi = UBadgeUi(),
) : UComponentDefaults

@Composable
fun uBadgeDefaults(): UBadgeDefaults = UTheme.config.find() ?: UBadgeDefaults()

@Composable
fun UBadge(
    label: String,
    modifier: Modifier = Modifier,
    color: UColor = uBadgeDefaults().color,
    …
    ui: UBadgeUi = UBadgeUi(),
)
```

- Parameter order: required data, `modifier`, looks (`color`, `variant`, `size`), behaviour,
  `accessibleLabel`, `ui`, the content slot last.
- State is controlled: `value` + `onValueChange`, `open` + `onOpenChange`, `selected` + `onSelect`.
- Lists are data (`items: List<U…Item>`) plus a content slot.
- Slots merge in the order “theme → variant → `defaults.ui` → the instance's `ui` → `modifier`”; the
  later modifier wins: `.….then(themed.base).then(ui.base).then(modifier)`.
- `accessibleLabel` is optional everywhere: a component never fails for the lack of a name. It takes
  the name from what is there already (visible text, a form field, a placeholder, a tooltip). Its
  stories still give every control a name and check it.
- Texts a screen reader hears that the caller does not pass (“Close”, for example) live in `Defaults`.
- Only components, their types and the theme are public. Everything else is `private` or `internal`.
- KDoc on a component: what it does, which keys it takes, where its name comes from.

## Theme

- Colours, radii, spacing and fonts come only from `UTheme.tokens`. No hard-coded colours and no
  `remember` holding a colour without a key.
- Paint with `uFill`, `uTextColor`, `uVariant`, `uFont`: they move smoothly when the theme changes. Your
  own `border`/`textColor` pass `transitionMs = tokens.motion.themeMs`.
- `(color, variant)` → colours: `UTheme.tokens.colors.variantStyle(color, variant)`; the three colours
  of a value are `colors.colorSet(color)`. For text on the window background take the `…Text` one
  (`colorSet(c).text`), not the fill.
- Sizes: `size.metrics` (height, font, horizontal padding, icon, gap).
- Do not cache maps or colour computations: the theme changes while a component is open.

## Accessibility and keyboard

- Role, name and states are set by `Modifier.semantics(Semantics(role = Role.…, label = …, checked = …))`.
  A field left `null` is not claimed. Relations: `SemanticsRef` + `Modifier.semanticsRef(ref)`, then
  `labelledBy = ref`, `describedBy`, `controls`, `activeDescendant`. Announcements:
  `ref.announce("…", assertive = false)`.
- Something that can be pressed is a `Button(modifier, onClick) { … }` (Enter, Space and click come with
  it) with the right role, or `Modifier.focusable()` + `onKey` + `onClick`.
- A composite widget (tabs, radio group, menu) is one Tab stop: `rememberURoving()` +
  `Modifier.uRovingItem(state, key, keys, selected, orientation, onMove = …)`.
- `Modifier.onKey { event -> … }` returns `true` only when it used the key.
- A disabled control: `Modifier.enabled(false)` + `uDimmed(true)` + `disabled = true` in semantics.
- When the focus leaves a roving group, its Tab stop is `selected` or the first item again. If the focus
  has to come back to the very item it left (as a submenu does), pass that item as `selected`.
- The focus ring: `Modifier.uFocusRing()` on everything focusable. Menu and list items are filled too,
  with `Modifier.uFocusFill(color)`: GTK draws no `:focus-visible` ring inside a popover.
- A form field: the control applies `Modifier.uFieldControl(Semantics(…))` instead of `semantics`, and
  `uInvalid(invalid)` for the looks; then `UFormField` ties name, description and error by itself.

## Over the content

- A menu, list, popover, tooltip: `dev.knshell.shell.Popup(open, onDismiss, side = side.toPopupSide(),
  align = align.toPopupAlign(), content = { UPopupSurface { … } }) { trigger() }`. Escape and a click
  outside call `onDismiss`; the focus returns by itself.
- The trigger of a menu, popover or tooltip is a slot `trigger: @Composable (UTrigger) -> Unit`. The
  component puts ARIA state, keys and focus into `UTrigger.modifier` and the action into
  `UTrigger.onClick`; the caller applies both to a focusable widget.
- Tab in a menu or list: close and `triggerRequester.moveFocus(backwards = event.shift)`. In a popover:
  `FocusScope(autoFocus = false, restoreFocus = false, onTabOut = { backwards -> … })`.
- Dialogs and toasts: `Portal { … }` (needs an `OverlayHost` above; the atlas provides one).
- The content of a popover or portal sees the theme of the place it is declared in.

## Peculiarities of the framework

- `minWidth`/`minHeight` are CSS sizes of the content, **without** padding and border.
- `Label` inherits colour and font from its ancestors; `align = 0f` pushes the text to the left.
- `Row`, `Column`, `Box` are a `GtkBox`: for a child to take all the room left use `Modifier.weight()`
  or `hExpand()`; alignment is `Modifier.align(h = …, v = …)`. Along the box's own axis a child has only
  its natural size, so centring there needs `weight()` as well.
- Modifiers: `framework/src/nativeMain/kotlin/dev/knshell/compose/Modifier*.kt`. Icons:
  `Icon(Lucide.Name, size = …, color = …)`; the icons used are packed from the sources automatically.
- `Entry` (`GtkEntry`) handles Enter and Escape itself: to hear them use `onKey(capture = true)`.
  `password = true` hides the characters.
- Anything that moves by itself (pulse, countdown, indeterminate progress) checks
  `UTheme.tokens.motion.animate` and stands still when it is `false`: stories have it `false`, because a
  golden picture has to come to rest. Animation frames:
  `LaunchedEffect(key) { while (true) withFrameNanos { … } }`.

## The standard of stories

The file `U<Name>Stories.kt`, the value `u<Name>Stories`, the group
`group("U<Name>", category = "Element" | "Feedback" | "Form" | "Navigation" | "Overlays")`.

| Story | What it shows |
|---|---|
| `Playground` | the component with args (`string`, `boolean`, `enum`); the group's `render` draws exactly it |
| `Variants` | a `color × variant` matrix (`view = MatrixView.Table`), if the component has them |
| `Sizes` | a matrix over `size`, if there is one |
| `States` | all states side by side; `states = listOf(InteractionState.Hover, InteractionState.Focus)` on the widget with `testTag("target")` (or `stateTarget`) |
| `Keyboard` | `play { }`: every row of the key table and a check of the state after it |
| `Accessibility` | `play { }`: `role`, `name`, the states of every part |
| `Examples` | typical uses: data from outside, `ui` slots, defaults from the theme |

- `docs("…")` in one paragraph: purpose, role, keys.
- A story with state keeps it in `remember { mutableStateOf(…) }`. The result of an action is shown as
  text (a `Label` with a tag), so that `play` can check it.
- A frame does not depend on time: timers in stories are stopped.
- An overlay story takes its room up front: `OverlayStage { … }`. The content of a popover is captured by
  `snapshot("open", "<tag>")`.
- A component invents no tags itself: a part that `play` refers to gets its tag from the caller, as a
  field of the item (`U…Item.testTag`) or a parameter (`rowTag`, `dayTag`).
- `testTag`s are unique within a story. `type(…)` types only latin letters, digits, space and `- . , /`.
- Actions and checks of `play`: `focus`, `click`, `hover`, `press(Key.…, shift = true)`, `type`,
  `setText`, `snapshot`, `expectAbsent`, `expect(tag).role() .name() .description() .text()
  .focused() .enabled() .selected() .expanded() .checked("mixed") .state("valuenow", "5.0")`.

A group needs no registration: the atlas takes every top level `val` that is not `private` and holds a
`group(…)` or `canvas(…)` in `src/linuxX64Atlas`. Its place in the sidebar comes from `category` and the
name.

## Checking

```bash
./gradlew :demo:shell-ui-kit:linuxX64Test          # logic and contrast
./gradlew :demo:shell-ui-kit:runAtlas              # the catalog in a window (-Pstory=UButton/Keyboard)
./gradlew :demo:shell-ui-kit:atlasGoldenCheck      # looks and play, Dark and Light
./gradlew :demo:shell-ui-kit:atlasGoldenRecord     # update the reference pictures
```

Reference pictures are not in git, each machine records its own: **first `atlasGoldenRecord` on code
without your changes**, then the changes and `atlasGoldenCheck`. After recording, look the pictures
over with your own eyes: recording accepts any looks.
