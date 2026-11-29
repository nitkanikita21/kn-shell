# shell-ui-kit

UI-кіт прикладу шелу: дизайн-система й 41 компонент на `framework` за патернами WAI-ARIA, з API в
дусі Nuxt UI. Це частина **прикладу** (`demo/`), а не API фреймворку.

<picture>
  <source media="(prefers-color-scheme: light)" srcset="../../docs/images/components-light.png">
  <img alt="Компоненти кіта" src="../../docs/images/components-dark.png">
</picture>

З цих компонентів зібрано й цілі вікна шелу (канвас «Shell windows» в каталозі):

![Налаштування, швидкі налаштування, системний монітор і плеєр](../../docs/images/shell-windows.png)

## Підключення

```kotlin
commonMain.dependencies { implementation(project(":demo:shell-ui-kit")) }
```

```kotlin
UTheme(tokens) {                         // на корені кожного вікна
    OverlayHost(Modifier.expand()) {     // шар для діалогів і тостів
        USurface(Modifier.expand().uToastShortcut(toaster)) {
            UButton("Save", onClick = { toaster.add(UToast("Saved", color = UColor.Success)) })
        }
        UToasterHost(toaster)
    }
}
```

`tokens` — це `DesignTokens.default()`, `DesignTokens.fromPalette(палітра, isDark, tuning)` або
власні. Тему можна міняти будь-коли: компоненти, зокрема відкриті popover-и й діалоги, переходять на
нові кольори плавно (`motion.themeMs`). `motion.animate = false` зупиняє все, що рухається саме.

Стандарти компонентів задаються в темі, а слоти — на екземплярі:

```kotlin
UTheme(config = UThemeConfig(UButtonDefaults(variant = UVariant.Soft))) {
    UButton("Delete", onClick = ::delete, color = UColor.Error, ui = UButtonUi(base = Modifier.radius(999)))
}
```

## Компоненти

| Категорія | Компоненти |
|---|---|
| Element | `UButton`, `UBadge`, `UCard`, `USeparator`, `UKbd`, `UAvatar`, `UStat`, `USparkline`, `UTable` |
| Feedback | `UProgress`, `UMeter`, `USpinner`, `USkeleton`, `UAlert`, `UToastCard` + `UToaster` + `UToasterHost` |
| Form | `UInput`, `UTextarea`, `UNumberInput`, `UFormField`, `USettingGroup` + `USettingRow`, `UCheckbox`, `USwitch`, `URadioGroup`, `UToggle` + `UToggleTile`, `UToggleGroup`, `USlider`, `USelect`, `UCombobox`, `UCalendar` |
| Navigation | `UTabs`, `UAccordion`, `UListbox`, `UTree`, `UToolbar` |
| Overlays | `UTooltip`, `UPopover`, `UDropdownMenu` (з підменю), `UContextMenu`, `UModal`, `UDrawer`, `UCommandPalette` |

Клавіші й ролі кожного — у KDoc і в `docs(…)` його story. Тригер меню, popover чи tooltip отримує
`UTrigger`: `{ t -> UButton("Menu", onClick = t.onClick, modifier = t.modifier) }`.

## Тости в панелі

Панель layer-shell замала для стосу тостів і типово не бере клавіатуру. Хост тримають в окремому
вікні: `barWindow(BarWindowSpec(layer = BarLayer.Overlay, keyboardMode = GTK_LAYER_SHELL_KEYBOARD_MODE_ON_DEMAND, …))` з
`UTheme` + `OverlayHost` + `UToasterHost` всередині. Автоматично такого вікна кіт не створює.

## Каталог і перевірки

```bash
./gradlew :demo:shell-ui-kit:runAtlas              # каталог; -Pstory=UButton/Keyboard
./gradlew :demo:shell-ui-kit:linuxX64Test          # логіка й контраст
./gradlew :demo:shell-ui-kit:atlasGoldenCheck      # вигляд і play-сценарії, Dark і Light
./gradlew :demo:shell-ui-kit:linkAtlasDebugExecutableLinuxX64 && scripts/a11y-check.py   # AT-SPI
```

Як писати компоненти й сторіси — [CONTRIBUTING.md](CONTRIBUTING.md).

## Перевірка зі скрінрідером (вручну)

`a11y-check.py` бачить, що ролі, назви й стани доходять до AT-SPI. Як це звучить, перевіряє людина:
запустіть каталог (`runAtlas`) у своїй сесії, увімкніть Orca (`orca`) і пройдіть:

- [ ] `UTabs/Playground`: Orca називає список вкладок, вкладку, «вибрано» й позицію.
- [ ] `UCheckbox/States`: «прапорець», назва, «відмічено / не відмічено / частково».
- [ ] `USwitch/Playground`: «перемикач», стан змінюється після Space.
- [ ] `URadioGroup/Playground`: назва групи, пункт, «вибрано»; стрілки озвучуються.
- [ ] `USlider/Playground`: значення озвучується під час зміни.
- [ ] `USelect/Playground`: «комбінований список», поточне значення; пункти у відкритому списку.
- [ ] `UFormField/States`: назва, підказка або помилка, «обов'язкове», «неправильне значення».
- [ ] `UDropdownMenu/Playground`: «меню», пункти, позначений пункт.
- [ ] `UModal/Playground`: після відкриття читаються заголовок і опис; фокус не виходить назовні.
- [ ] `UToast/Stack`: нове повідомлення озвучується саме, помилка — одразу; F8 переносить фокус.
- [ ] `UProgress/Playground`: «індикатор поступу» з відсотками.
- [ ] `UToggle/Playground`, `UToggleGroup/Playground`: «натиснуто»; у групі назва й вибраний сегмент.
- [ ] `UListbox/Playground`, `UTree/Playground`: список і пункт, у дереві рівень і «розгорнуто».
- [ ] `UTable/Playground`, `UCalendar/Playground`: рядок і колонка; день називається повною датою.
- [ ] `UCombobox/Playground`, `UCommandPalette/Open`: пункт, на який вказують стрілки, озвучується.
- [ ] `UNumberInput/Playground`, `UMeter/Playground`: значення й межі.
- [ ] `UContextMenu/Playground`, `UDrawer/Playground`: меню з клавіатури; фокус не виходить із панелі.

## Відомі межі

- Індикатор `loading` у кнопці не обертається; для обертання є `USpinner`.
- `UAvatar` і картинка тоста беруть лише локальні файли.
- Вбудовані тексти («Close», «Send») англійські; змінюються через `Defaults` компонента.
- `UCommandPalette` і `UCombobox` не прокручують список за підсвіченим пунктом: у фреймворку немає
  прокрутки до віджета.
- `UTable` без сортування, `UTree` і `UListbox` без вибору кількох.
- `UDrawer` зʼявляється без анімації й заокруглений з усіх боків.
- Валідації форм немає.
