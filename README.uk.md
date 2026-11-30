# kn-shell

[English](README.md) · **Українська**

**Десктопний шел для Wayland на Kotlin/Native: інтерфейс описується в Compose, малюється нативними
віджетами GTK 4, а система (композитор, звук, медіа, сповіщення) живе в Rust.**

![Вікна шелу, зібрані з UI-кіта](docs/images/shell-windows.png)

<sub>Канвас «Shell windows» з каталогу кіта: налаштування, швидкі налаштування, системний монітор і плеєр.
Дані вигадані, самі віджети справжні.</sub>

## Що тут є

| | |
|---|---|
| **Фреймворк** [`framework/`](framework/MODULE.md) | Compose Runtime поверх GTK 4: `Row`/`Column`/`Box`, `Modifier`, анімації, вікна й панелі layer-shell, popover-и, клавіатура, фокус, ARIA-семантика, реактивні сервіси системи |
| **Atlas** [`atlas/`](docs/atlas.md) | Каталог компонентів у дусі Storybook: stories, матриці варіантів, канваси, сценарії клавіатури, візуальна перевірка знімками й MCP-сервер |
| **UI-кіт** [`demo/shell-ui-kit/`](demo/shell-ui-kit/README.md) | 41 доступний компонент за патернами WAI-ARIA з API в дусі Nuxt UI, тема з кольорів шпалер |
| **Приклад шелу** [`demo/shell-app/`](demo/shell-app/README.md) | Панель layer-shell на фреймворку й кіті |
| **Композитор без екрана** [`headless-compositor/`](headless-compositor/README.md) | Невеликий Wayland-композитор на Rust: GTK-тести й знімки без вікон на робочому столі |

> `demo/` є **прикладом** використання фреймворку, а не його частиною: на нього не можна спиратися як
> на залежність. Залежності йдуть в один бік: `shell-app` → `shell-ui-kit` → `framework`.

## Як це виглядає в коді

```kotlin
fun main() = Shell.run {
    barWindow(BarWindowSpec(height = 36)) {
        val volume by Shell.services.volume.state.collectAsState()

        CenterBox(
            modifier = Modifier.fillWidth(),
            start = { Label("kn-shell") },
            center = { Space(16) },
            end = { Label("Volume $volume%") },
        )
    }
}
```

Вікна оголошуються, а не збираються руками; усе малюється GTK, перемальовується Compose, а стан системи
приходить як `StateFlow`.

## Компоненти

<picture>
  <source media="(prefers-color-scheme: light)" srcset="docs/images/components-light.png">
  <img alt="Компоненти UI-кіта" src="docs/images/components-dark.png">
</picture>

<sub>Це еталонні знімки візуальної перевірки: так компоненти малюються насправді, у темній і світлій
темі.</sub>

```kotlin
UTheme(tokens) {
    val toaster = rememberUToaster()
    OverlayHost(Modifier.expand()) {
        USurface(Modifier.expand()) {
            UButton("Save", onClick = { toaster.add(UToast("Saved", color = UColor.Success)) })
        }
        UToasterHost(toaster)
    }
}
```

## Atlas

Кожен компонент має stories: значення параметрів міняються на льоту, матриця показує всі варіанти
разом.

![Матриця варіантів кнопки](docs/images/atlas-matrix.png)

<table>
  <tr>
    <td width="50%"><img src="docs/images/atlas-canvas.png" alt="Канвас із панорамою й масштабом"></td>
    <td width="50%"><img src="docs/images/atlas-script.png" alt="Сценарій клавіатури по кроках"></td>
  </tr>
  <tr>
    <td><b>Канваси.</b> Увесь кіт чи цілі екрани на одному полотні з панорамою й масштабом.</td>
    <td><b>Сценарії.</b> Клавіатурна поведінка записана кодом, переглядається по кроках або наживо.</td>
  </tr>
</table>

![Повна перевірка знімків](docs/images/atlas-check.png)

**Візуальна перевірка** знімає кожну story без екрана, порівнює з еталоном піксель у піксель і виконує
сценарії. Прогін ділиться між процесами: 1318 знімків кіта проходять приблизно за 2 хвилини на 8
процесах (процесор на 12 потоків).

Докладніше: [`docs/atlas.md`](docs/atlas.md).

## Швидкий старт

Потрібні Linux x86_64, GTK 4.24+, gtk4-layer-shell, librsvg, fontconfig, libepoxy, Rust (rustup) і
JDK 21. Повний список і пояснення в [`docs/getting-started.md`](docs/getting-started.md).

```bash
git clone https://github.com/nitkanikita21/kn-shell.git
cd kn-shell

./gradlew :demo:shell-ui-kit:runAtlas       # каталог компонентів у вікні
./gradlew run                               # приклад панелі (композитор із layer-shell)
./gradlew run -Pdemo                        # те саме і вікно-демо кіта
./gradlew -t dev                            # debug-збірка, перезапуск після кожної зміни
```

Перша збірка довга й потребує мережі: Gradle, тулчейн Kotlin/Native, крейти та шрифти.

## Як воно влаштоване

```
 ваш код            Shell.run { barWindow { MyBar() } }
                         │
 framework          Compose Runtime ──▶ GtkApplier ──▶ GTK 4 + gtk4-layer-shell ──▶ Wayland
                         ▲
                         │  UniFFI
 rust-core          вікна · workspaces · медіа · звук · мережа · батарея · сповіщення
```

Подробиці: [`docs/architecture.md`](docs/architecture.md).

## Модулі

| Модуль | Що в ньому |
|---|---|
| [`framework/`](framework/MODULE.md) | міст до GTK, Compose DSL, вікна, сервіси, інспектор |
| [`rust-core/`](rust-core/README.md) | системні сервіси, експортовані в Kotlin через UniFFI |
| [`palette-core/`](palette-core/README.md) | палітра зі шпалер |
| [`icons/core/`](icons/core/MODULE.md), `icons-packs/`, [`icons-plugin/`](icons-plugin/MODULE.md) | типізовані іконки (Lucide) і їх генерація |
| `atlas/core`, `atlas/plugin`, `atlas/processor`, `atlas/mcp` | каталог: DSL і UI, Gradle-плагін, KSP, MCP-демон |
| [`headless-compositor/`](headless-compositor/README.md) | Wayland-композитор без екрана |
| [`demo/`](demo/shell-app/README.md) | приклади: UI-кіт і шел |

Усі документи (англійською): [`docs/README.md`](docs/README.md).

## Стан

Це робота в процесі, а не готовий продукт.

- Лише `linuxX64`. Панелям потрібен композитор із wlr-layer-shell (Hyprland, Sway, Niri); на
  GNOME/Mutter вони стають звичайними вікнами.
- `framework` і `atlas` поки ніде не публікуються: користуватися ними можна лише всередині цього
  репозиторію.
- Еталонні знімки не зберігаються в git: вони залежать від версій GTK, cairo й шрифтів, тож
  записуються на кожній машині.

## Ліцензія

[MIT](LICENSE). Сторонні бібліотеки, а також завантажені шрифти й іконки мають власні ліцензії.
