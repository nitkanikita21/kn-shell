# Архітектура

```
┌──────────────────────────────────────────────────────────────────────┐
│ ваш шел (приклад: demo/shell-app + demo/shell-ui-kit)                │
└───────────────▲──────────────────────────────────────────────────────┘
                │
┌───────────────┴──────────────────────────────────────────────────────┐
│ framework (бібліотека Kotlin/Native)                                 │
│                                                                      │
│  Compose Runtime              GtkApplier              GTK 4 (cinterop)│
│  Recomposer, State   ───▶     Applier<GtkNode>  ───▶  віджети        │
│  анімації                     Modifier → CSS          CSS-провайдери │
│       ▲                                                    │         │
│       │ GtkFrameClock (vsync, лише коли потрібен кадр)     │         │
│       │ GLibDispatcher (g_idle_add)                        ▼         │
│                                          gtk4-layer-shell ──▶ Wayland│
└───────────────▲──────────────────────────────────────────────────────┘
                │ UniFFI (Kotlin/Native ←→ Rust)
┌───────────────┴──────────────────────────────────────────────────────┐
│ rust-core (staticlib)                                                │
│  вікна · workspaces і submap (Hyprland IPC) · медіа (MPRIS)          │
│  звук (pactl) · мережа · батарея · CPU і памʼять · спектр (cava)     │
│  сповіщення (freedesktop)                                            │
└──────────────────────────────────────────────────────────────────────┘
```

Один процес має рівно одну ініціалізацію GTK, один цикл GLib, диспетчер, годинник кадрів, Recomposer і
реєстр сервісів. Вікна лише додають `Composition`.

## Як крутиться композиція

1. **`GLibDispatcher`** — `CoroutineDispatcher`, що ставить роботу через `g_idle_add`, тож
   перекомпозиція йде в головному потоці GTK.
2. **`GtkFrameClock`** — `MonotonicFrameClock` поверх `GdkFrameClock`. Один кадр отримують усі, хто
   чекає `withFrameNanos`; callback кадру встановлено лише тоді, коли кадр комусь потрібен. Нерухомий
   інтерфейс **не запитує кадрів зовсім**. Зміни стану збираються в одне повідомлення Recomposer-у.
3. **`GtkApplier`** переносить дерево Compose на віджети GTK: створює, вставляє, переставляє й прибирає
   їх.
4. **`Modifier`** перетворюється на виклики GTK (відступи, розмір, вирівнювання) і на CSS окремого
   віджета. Тема робочого столу нічого не малює: усе, що видно, задано модифікаторами.
5. **Розкладку** рахує власний `GtkLayoutManager` на C (`rust-core/src/kn_box_layout.c`), правила — у
   [`layout-model.md`](layout-model.md).

## Анімації

`animation-core` від Compose не публікується для `linuxX64`, тож у фреймворку своя пружина поверх
`withFrameNanos` і окремий рушій розміру контейнерів: значення анімації належить Compose, а пасивний
layout manager лише застосовує його. Кольори анімуються переходами GTK CSS.

## Памʼять

Kotlin/Native має власний збирач сміття, GTK — лічильник посилань. На межі діє одне правило: **усе, що
віддається в callback GTK, має бути звільнене разом із віджетом.** Для цього є лише `connectSignal`,
`addTimeout` або пара `pinned` / `releasePinned` (`compose/Pinned.kt`). Прямий `StableRef` без пари
`dispose` тримає обʼєкт вічно. За цим стежить `NodeReleaseGraphicsTest`.

## UniFFI і потоки

- Стан сервісів Rust живе в глобальних реєстрах; callback-и `Send + Sync`.
- Rust викликає Kotlin зі своїх потоків. Callback лише пише в `MutableStateFlow` і ніколи не чіпає GTK.
- Усі виклики GTK — тільки в головному потоці GLib.

## Рішення, які відрізняються від очевидних

| Рішення | Чому |
|---|---|
| Власний C interop замість `gtk-kn` | `gtk-kn` заархівований і не опублікований у Maven; модуля для Compose в ньому немає |
| `pactl` замість libpulse чи pipewire-rs | `pipewire-pulse` говорить протоколом PulseAudio; менше небезпечного коду |
| `--allow-shlib-undefined` під час лінкування | sysroot Kotlin/Native старіший за glibc, якої потребує системний GTK; символи знаходяться під час запуску |
| Власний композитор без екрана | KWin, weston чи cage — важкі системні залежності; тут вистачає невеликого коду на Rust |

Версії всього зібрані в [`gradle/libs.versions.toml`](../gradle/libs.versions.toml) і `Cargo.toml`
крейтів.

## Обмеження

- Сервіс гучності опитує `pactl` раз на 500 мс.
- MPRIS опитується й бере перший доступний плеєр.
- Workspaces і submap повʼязані з Hyprland; без сокета подій workspaces опитуються.
- Рендерер GTK типовий (GL чи Vulkan); без GPU — `GSK_RENDERER=cairo`.
