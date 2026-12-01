package dev.knshell.app.feature.window


import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.knshell.app.core.format.ellipsize
import dev.knshell.app.core.format.fillPlaceholders
import dev.knshell.app.core.format.requireKnownPlaceholders
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.ui.Indicator
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.app.ui.IndicatorLook
import dev.knshell.app.ui.IndicatorStyle
import dev.knshell.core.ActiveWindow
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.HyprlandService
import dev.knshell.services.ShellService
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Params of the `window` widget, the focused window, and its looks (see [IndicatorLook]).
 *
 * - [format]: its text, with `{title}` and `{class}` (the app, such as `kitty`);
 * - [maxLength]: a longer text is cut with `…`; the whole of it is in the tooltip; 0 cuts nothing;
 * - [empty]: the text while no window is focused; empty hides the widget.
 */
@Serializable
data class WindowParams(
    val format: String = "{title}",
    @SerialName("max-length") val maxLength: Int = 40,
    val empty: String = "",
    override val style: IndicatorStyle = IndicatorStyle.Badge,
    override val color: IndicatorColor = IndicatorColor.Neutral,
    override val icon: Boolean = true,
    override val border: Boolean = false,
) : IndicatorLook {
    init {
        requireKnownPlaceholders(format, WINDOW_PLACEHOLDERS)
        require(maxLength >= 0) { "max-length is 0 or more, got $maxLength" }
    }

    /** The whole text for [window], or [empty] without one. */
    fun text(window: ActiveWindow?): String {
        if (window == null || (window.title.isEmpty() && window.`class_`.isEmpty())) return empty
        return fillPlaceholders(format) { name ->
            when (name) {
                "title" -> window.title
                "class" -> window.`class_`
                else -> null
            }
        }
    }

    /** [text] cut to [maxLength]. */
    fun shortText(window: ActiveWindow?): String {
        return text(window).ellipsize(maxLength)
    }
}

/** The placeholders of [WindowParams.format]. */
val WINDOW_PLACEHOLDERS = listOf("title", "class")

class WindowWidget(private val service: HyprlandService) : WidgetFactory<WindowParams> {
    override val id: String = "window"
    override val params: KSerializer<WindowParams> = WindowParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: WindowParams) {
        val window by service.activeWindow.collectAsState()
        ActiveWindowIndicator(params.shortText(window), params.text(window), params)
    }
}

/** [text] with the [full] text in the tooltip; nothing when [text] is empty. */
@Composable
fun ActiveWindowIndicator(text: String, full: String, params: WindowParams) {
    if (text.isEmpty()) return
    Indicator(text = text, look = params, icon = Lucide.AppWindow, accessibleLabel = "Window: $full", tooltip = full)
}

val windowModule = module {
    single { WindowWidget(get()) } bind WidgetFactory::class
}
