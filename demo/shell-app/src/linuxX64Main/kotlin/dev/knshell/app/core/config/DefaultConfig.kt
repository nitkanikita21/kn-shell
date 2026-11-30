package dev.knshell.app.core.config

/** The configuration in code: the shell's look until the config files are read. */
fun defaultShellConfig(): ShellConfig = ShellConfig(
    bars = listOf(
        BarConfig(
            id = "main",
            position = BarPosition.Top,
            start = listOf(WidgetEntry("workspaces")),
            center = listOf(WidgetEntry("workspaces")),
            end = listOf(WidgetEntry("cpu"), WidgetEntry("gpu"), WidgetEntry("ram")),
        ),
    ),
    theme = ThemeConfig(),
)
