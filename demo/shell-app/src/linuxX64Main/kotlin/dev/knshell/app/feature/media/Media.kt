package dev.knshell.app.feature.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.knshell.app.core.format.ellipsize
import dev.knshell.app.core.format.fillPlaceholders
import dev.knshell.app.core.format.requireKnownPlaceholders
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.ui.Effect
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.app.ui.effectFill
import dev.knshell.compose.Align
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.height
import dev.knshell.compose.onClick
import dev.knshell.compose.onScroll
import dev.knshell.compose.onSecondaryClick
import dev.knshell.compose.padding
import dev.knshell.compose.pointerCursor
import dev.knshell.compose.semantics
import dev.knshell.core.MediaState
import dev.knshell.core.spawnCommand
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.MediaService
import dev.knshell.services.ShellService
import dev.knshell.services.SpectrumService
import dev.knshell.services.bucketLevels
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.theme.UTheme
import kotlin.time.TimeSource
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How the `media` widget is drawn. */
@Serializable
enum class MediaStyle {
    /** A small equaliser while it plays, a pause icon when not, then the text. */
    @SerialName("waybar") Waybar,

    /** While it plays, the text on a capsule painted with the effect; paused, a quiet badge. */
    @SerialName("capsule") Capsule,
}

/**
 * Params of the `media` widget, the player that plays.
 *
 * - [style]: `waybar` or `capsule`;
 * - [format]: the text, with `{artist}`, `{title}`, `{player}` and `{status}`; [maxLength] cuts it;
 * - [eqBars] and [eqStyle]: the equaliser of `waybar` (0 bars hides it);
 * - [effect], [color] and [accent]: the equaliser, and the capsule, which is never a gradient: it
 *   takes `glow` and `pulse`, and is plain otherwise;
 * - [rightClick]: a command run on a right click, such as `amberol`; [scroll] switches tracks;
 * - [border]: a one pixel border, in the colour.
 *
 * A click plays or pauses. Without a player the widget is hidden.
 */
@Serializable
data class MediaParams(
    val style: MediaStyle = MediaStyle.Waybar,
    val format: String = "{artist} - {title}",
    @SerialName("max-length") val maxLength: Int = 35,
    @SerialName("eq-bars") val eqBars: Int = 6,
    @SerialName("eq-style") val eqStyle: SpectrumStyle = SpectrumStyle.Bars,
    val effect: Effect = Effect.Gradient,
    val color: IndicatorColor = IndicatorColor.Primary,
    val accent: IndicatorColor = IndicatorColor.Secondary,
    @SerialName("right-click") val rightClick: String? = null,
    val scroll: Boolean = true,
    val border: Boolean = false,
) {
    init {
        requireKnownPlaceholders(format, MEDIA_PLACEHOLDERS)
        require(maxLength >= 0) { "max-length is 0 or more, got $maxLength" }
        require(eqBars in 0..32) { "eq-bars is 0 to 32, got $eqBars" }
    }

    /** The text for [media]; an empty part (no artist) leaves no dangling separator. */
    fun text(media: MediaState): String = fillPlaceholders(format) { name ->
        when (name) {
            "artist" -> media.artist
            "title" -> media.title
            "player" -> media.player
            "status" -> if (media.playing) "Playing" else "Paused"
            else -> null
        }
    }.trim(' ', '-', '·', '|').ellipsize(maxLength)
}

/** The placeholders of [MediaParams.format]. */
val MEDIA_PLACEHOLDERS = listOf("artist", "title", "player", "status")

class MediaWidget(private val media: MediaService, private val spectrum: SpectrumService) : WidgetFactory<MediaParams> {
    override val id: String = "media"
    override val params: KSerializer<MediaParams> = MediaParams.serializer()
    override val services: List<ShellService> = listOf(media, spectrum)

    @Composable
    override fun Content(params: MediaParams) {
        val state by media.state.collectAsState()
        if (!state.available) return
        val bars by spectrum.state.collectAsState()
        MediaIndicator(state, bucketLevels(bars, params.eqBars.coerceAtLeast(1)), params, media)
    }
}

@Composable
fun MediaIndicator(state: MediaState, levels: DoubleArray, params: MediaParams, media: MediaService) {
    val tokens = UTheme.tokens
    val metrics = USize.Md.metrics
    val text = params.text(state)
    val capsule = params.style == MediaStyle.Capsule
    val badge = tokens.colors.variantStyle(params.color.ui, UVariant.Soft)
    val border = tokens.colors.variantStyle(params.color.ui, UVariant.Subtle).border.takeIf { params.border }
    val fill = tokens.colors.colorSet(params.color.ui)
    val foreground = if (capsule && state.playing) fill.onFill else badge.foreground
    val scrolled = remember { ScrollGate() }
    UTooltip(text = mediaTooltip(state), side = USide.Bottom) { trigger ->
        Row(
            spacing = GAP,
            modifier = Modifier
                .align(v = Align.Center)
                .height(metrics.height - 12)
                .padding(horizontal = metrics.paddingX - 4)
                .then(
                    if (capsule && state.playing) {
                        Modifier.effectFill(
                            params.effect.takeUnless { it == Effect.Gradient } ?: Effect.None,
                            fill.fill,
                            tokens.colors.colorSet(params.accent.ui).fill,
                            RADIUS,
                            level = levels.average().toFloat(),
                            border = border,
                        )
                    } else {
                        Modifier.effectFill(Effect.None, badge.background, badge.background, RADIUS, border = border)
                    },
                )
                .uTextColor(foreground)
                .uFont(metrics.fontSize - 1)
                .pointerCursor()
                .onClick {
                    media.togglePlayPause()
                    trigger.onClick()
                }
                .then(if (params.scroll) Modifier.onScroll { _, dy -> if (scrolled.pass()) { if (dy < 0) media.previous() else media.next() } } else Modifier)
                .then(params.rightClick?.let { command -> Modifier.onSecondaryClick { _, _ -> spawnCommand(command) } } ?: Modifier)
                .semantics(Semantics(role = Role.Button, label = "Media: ${if (state.playing) "playing" else "paused"} $text"))
                .then(trigger.modifier),
        ) {
            if (params.style == MediaStyle.Waybar && state.playing && params.eqBars > 0) {
                SpectrumDrawing(
                    levels = levels,
                    look = spectrumLook(params.eqStyle, 2, 1, metrics.icon, params.effect, params.color, params.accent),
                    modifier = Modifier.align(v = Align.Center),
                )
            } else {
                StateIcon(state, foreground)
            }
            if (text.isNotEmpty()) Label(text, modifier = Modifier.align(v = Align.Center))
        }
    }
}

/** Music while it plays, a pause sign while it does not. */
@Composable
private fun StateIcon(state: MediaState, color: dev.knshell.compose.Color) {
    Icon(if (state.playing) Lucide.Music else Lucide.Pause, modifier = Modifier.align(v = Align.Center), size = USize.Md.metrics.icon, color = color)
}

/** The title, the artist, and the player with its state. */
fun mediaTooltip(state: MediaState): String = listOf(
    state.title,
    state.artist,
    "${state.player} · ${if (state.playing) "playing" else "paused"}",
).filter { it.isNotBlank() }.joinToString("\n")

/** Lets one scroll through per [GATE_MS]: a touchpad sends many small ones for one gesture. */
private class ScrollGate {
    private var last: TimeSource.Monotonic.ValueTimeMark? = null

    fun pass(): Boolean {
        val now = TimeSource.Monotonic.markNow()
        val previous = last
        if (previous != null && (now - previous).inWholeMilliseconds < GATE_MS) return false
        last = now
        return true
    }
}

private const val GAP = 6
private const val RADIUS = 10
private const val GATE_MS = 300
