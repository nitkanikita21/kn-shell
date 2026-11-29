# Збірка, запуск і тести

## Що потрібно

| Що | Навіщо |
|---|---|
| Linux x86_64 | єдиний таргет (`linuxX64`) |
| GTK **4.24+** з `gio-unix-2.0` | інтерфейс; `PixelImage` використовує API 4.24 |
| gtk4-layer-shell 1.x | панелі й оверлеї |
| librsvg, fontconfig, libepoxy | іконки, шрифти, шейдери |
| `pkg-config` і заголовки перелічених бібліотек, `wayland-client` | C interop |
| Rust з **rustup** | `rust-core`, `palette-core`, композитор, MCP; Gobley реєструє таргет через rustup |
| JDK 21 | Gradle |
| `cava`, `playerctl`, `pactl` | під час роботи шелу: спектр, медіа, гучність |
| `awww` | необовʼязково: приклад шелу бере з нього шпалери для палітри |
| `fc-scan`, `fc-list`, `tar` | шрифти атласу |
| `python-gobject`, `at-spi2-core` | лише для `scripts/a11y-check.py` |

На Arch бібліотеки: `pacman -S gtk4 gtk4-layer-shell librsvg fontconfig libepoxy wayland pkgconf`.

Панелям потрібен композитор із протоколом wlr-layer-shell (Hyprland, Sway, Niri). На GNOME/Mutter
панель стає звичайним вікном. Каталог компонентів і тести працюють будь-де.

## Перша збірка

Потрібна мережа: залежності Gradle, тулчейн Kotlin/Native (близько 1 ГБ), крейти, набір іконок і
шрифти атласу. Далі все береться з кешу.

Якщо в корені є `.tools/env.sh`, `gradlew` і скрипти підхоплюють його самі (локальні `JAVA_HOME`,
кеші й тулчейн Rust). Без нього використовуються системні.

IntelliJ IDEA запускає Gradle напряму; `Sync` працює без додаткових налаштувань, якщо Gradle JVM —
JDK 21.

## Запуск

```bash
./gradlew :demo:shell-ui-kit:runAtlas                  # каталог компонентів
./gradlew :demo:shell-ui-kit:runAtlas -Pstory=UButton/Keyboard

./scripts/run.sh                                       # приклад шелу, release
KN_SHELL_DEMO=1 ./scripts/run.sh                       # і вікно-демо кіта
./scripts/dev.sh --watch                               # debug з перезбіркою на кожну зміну
```

Довше про приклад шелу: [`demo/shell-app/README.md`](../demo/shell-app/README.md).

## Тести

```bash
# логіка, без дисплея
./gradlew :framework:linuxX64Test :atlas:core:linuxX64Test :icons:core:linuxX64Test :demo:shell-ui-kit:linuxX64Test

# GTK: під headless-compositor, на робочому столі нічого не зʼявляється
./gradlew :framework:linuxX64GraphicsTest :atlas:core:linuxX64GraphicsTest :icons:core:linuxX64GraphicsTest

# Rust, KSP-процесор, Gradle-плагін
./gradlew :atlas:mcp:check :headless-compositor:check
./gradlew :atlas:processor:test
./gradlew -p atlas/plugin test
```

## Візуальна перевірка

Еталонів у git немає. На новій машині (чи після оновлення GTK, cairo або шрифтів) спершу запишіть їх
на коді без своїх змін, а далі перевіряйте:

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenRecord         # записати
./gradlew :demo:shell-ui-kit:atlasGoldenCheck          # порівняти
```

Скільки процесів ділять прогін, налаштовується для конкретної машини:

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Patlas.goldenWorkers=8    # на один раз
echo 'atlas.goldenWorkers=8' >> local.properties                         # назавжди тут, не в git
```

Типово 4 (на машині менш ніж із 8 потоками — половина потоків). Кожен процес із власним композитором
бере орієнтовно 100 МБ памʼяті.

## Доступність

```bash
./gradlew :demo:shell-ui-kit:linkAtlasDebugExecutableLinuxX64 :headless-compositor:cargoBuild
scripts/a11y-check.py                                   # що бачить AT-SPI
```

Звучання в Orca перевіряється вручну за чеклістом у
[README кіта](../demo/shell-ui-kit/README.md#перевірка-зі-скрінрідером-вручну).
