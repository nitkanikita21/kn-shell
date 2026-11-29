# Atlas

Каталог компонентів для `framework`: аналог Storybook чи `@Preview`, але з нативними віджетами GTK.
У ньому компонент дивляться з різними параметрами, перевіряють клавіатуру й доступність, порівнюють
знімки та керують усім цим із Claude через MCP.

![Матриця варіантів кнопки з панелями оточення й параметрів](images/atlas-matrix.png)

Тут коротко, як ним користуватися. Усі деталі й крайні випадки — у
[повному описі](storybook/README.uk.md).

## Підключення

```kotlin
// settings.gradle.kts
pluginManagement { includeBuild("atlas/plugin") }

// кореневий build.gradle.kts
plugins {
    id("dev.knshell.atlas") apply false
    alias(libs.plugins.ksp) apply false
}

// build.gradle.kts модуля з таргетом linuxX64
plugins { id("dev.knshell.atlas") }

atlas {                                   // усе необовʼязкове
    title = "My kit"
    categories("Showcase", "Form")        // ці категорії першими
    fonts("src/fonts")                    // шрифти знімків: тека або fonts { url(…) }
}
```

Stories лежать у `src/linuxX64Atlas/kotlin`, тож у застосунок не потрапляють. Реєструвати їх не треба:
в атласі опиняється кожен не`private` top-level `val` з групою, канвасом чи `controls`.

## Story

```kotlin
val buttonStories = group("UButton", category = "Element") {
    docs("Дія. Роль button: Enter, Space і клік виконують onClick.")

    val label by string("Зберегти")
    val variant by enum(UVariant.Solid)
    val color by enum(UColor.Primary)
    val loading by boolean(false)

    render { v ->
        UButton(
            v[label],
            onClick = {},
            modifier = Modifier.testTag("target"),
            color = v[color],
            variant = v[variant],
            loading = v[loading],
        )
    }

    story("Playground")
    variants("Variants", view = MatrixView.Table) { axis(color); axis(variant) }
}
```

- `string`, `boolean`, `enum`, `choice`, `int`, `float`, `color` стають полями в панелі праворуч.
- `variants` будує матрицю: усі комбінації осей, групами або таблицею.
- `story("Назва") { … }` може мати власний вміст замість `render` групи.

## Сценарії: клавіатура й доступність

```kotlin
story(
    "Keyboard",
    states = listOf(InteractionState.Hover, InteractionState.Focus),
    play = Play {
        focus("save")
        press(Key.Enter)
        expect("count").text("Натиснуто: 1")
        press(Key.Tab)
        expect("busy").focused()
        snapshot("tabbed")
    },
) { SaveButtons() }
```

Клавіші справжні: їх натискає віртуальна клавіатура композитора. `expect` перевіряє роль, назву,
текст, фокус і ARIA-стани. `states` і `snapshot` дають додаткові знімки.

![Сценарій меню по кроках](images/atlas-script.png)

На вкладці «Сценарій» видно кадр кожного кроку; «Дивитися наживо» виконує його перед вами з паузою,
покроковим режимом і вибором швидкості.

## Канваси

Одне полотно з панорамою й масштабом, на якому поруч стоять власні блоки та записи з груп.

```kotlin
val showcase = canvas("UI-кіт", category = "Showcase") {
    section("Кнопки") {
        block("Дії", width = 480) { Actions() }
        include(buttonStories, "Variants", width = 760)
    }
}
```

![Канвас UI-кіта](images/atlas-canvas.png)

Мишею: тягнути тло, коліщатком прокручувати, `Ctrl`+коліщатко — масштаб. Тачпадом: два пальці й
щипок. Клавішами: стрілки, `Ctrl` `+`/`-`, `Ctrl+0`, `Ctrl+9`.

## Оточення

Атлас сам нічого не стилізує: чим обгорнути stories і що в цьому можна міняти, вирішує каталог.

```kotlin
val look = controls {
    section("Тема")
    val mode by choice("Режим", listOf("Dark", "Light"), "Dark")
    val radius by int("Заокруглення", 8, 0..24)

    golden("Dark") { mode set "Dark" }      // для кожного набору свої еталони
    golden("Light") { mode set "Light" }

    wrap { v, story -> MyTheme(v[mode] == "Dark", v[radius]) { story() } }
}
```

## Візуальна перевірка

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenRecord                        # записати еталони
./gradlew :demo:shell-ui-kit:atlasGoldenCheck                         # порівняти й виконати сценарії
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Pstory=UButton/Keyboard
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Patlas.goldenWorkers=8
```

- Порівняння піксель у піксель, без допуску; масштаб знімків типово 2×.
- Прогін іде без екрана, під `headless-compositor`, програмним рендером і лише з оголошеними
  шрифтами.
- Еталони не зберігаються в git. Після клону спершу `atlasGoldenRecord`, потім міняйте вигляд.
- Прогін ділиться між процесами: типово 4, своє число — у `local.properties`
  (`atlas.goldenWorkers=8`).

Те саме є у вікні: кнопки «Перевірити всі знімки», «Перевірити story», «Перевірити групу».

![Екран перевірки під час прогону](images/atlas-check.png)

Відмінності видно на вкладці «Різниця» (поруч, накладанням чи перемиканням), там же «Прийняти».

## MCP для Claude

```bash
cargo install --path atlas/mcp                  # один раз на машину
claude mcp add --scope user atlas -- atlas-mcp
```

Claude відкриває атлас на приватному дисплеї (на робочому столі нічого не зʼявляється), знаходить
stories, міняє параметри, читає дерево віджетів, натискає клавіші, робить знімки й запускає перевірки.
Перелік інструментів — у [повному описі](storybook/README.uk.md#mcp-керування-атласом-з-claude).

## Обмеження

- Миші в композиторі немає: кліки виконує інспектор, а hover і pressed ставляться примусово.
- Layer-shell у композиторі немає, тож панелі так не перевіряються.
- `framework` і `atlas:core` поки не публікуються: атлас працює лише всередині цього репозиторію.
