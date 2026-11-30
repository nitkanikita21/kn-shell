package dev.knshell.app.feature.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.uikit.theme.TypeScale
import dev.knshell.uikit.theme.UTheme

/** The shell sets all its text in the monospace Nerd Font; it must be installed on the system. */
private const val SHELL_FONT = "JetBrainsMono Nerd Font"

private val shellTypography = TypeScale(fontFamily = SHELL_FONT, monoFamily = SHELL_FONT)

/**
 * The theme of the shell for everything inside: the kit's components take their look from the tokens
 * the [ThemeService] derives from the wallpaper. Put it at the root of every window; popovers and
 * dialogs inherit it. The caller passes the service in; the composable does not look it up.
 */
@Composable
fun ShellTheme(themeService: ThemeService, content: @Composable () -> Unit) {
    val tokens by themeService.tokens.collectAsState()
    UTheme(tokens.copy(typography = shellTypography), content = content)
}
