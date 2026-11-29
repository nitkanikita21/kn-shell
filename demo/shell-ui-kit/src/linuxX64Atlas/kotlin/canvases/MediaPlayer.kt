// ---------------------------------------------------------------------------
// A media player in two sizes: the window with its queue, and the strip a bar or a panel has room
// for. Both are driven by one made-up playback that moves only while it plays.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Box
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.Tristate
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.gradient
import dev.knshell.compose.hExpand
import dev.knshell.compose.radius
import dev.knshell.compose.semantics
import dev.knshell.compose.size
import dev.knshell.compose.vExpand
import dev.knshell.compose.weight
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.feedback.UProgress
import dev.knshell.uikit.components.form.USlider
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.theme.UTheme
import kotlinx.coroutines.delay

private class Track(val title: String, val artist: String, val seconds: Int)

private val queue = listOf(
    Track("Нічний трамвай", "Тихі вулиці", 214),
    Track("Дощ на підвіконні", "Тихі вулиці", 187),
    Track("Світло з кухні", "Ранкова зміна", 243),
    Track("Остання станція", "Ранкова зміна", 201),
)

/** What is playing and where in it. */
@Stable
private class Playback {
    var index by mutableStateOf(0)
        private set
    var position by mutableStateOf(72f)
    var playing by mutableStateOf(false)
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf(false)

    val track: Track get() = queue[index]

    fun select(target: Int) {
        index = target.mod(queue.size)
        position = 0f
    }

    /** One second further, into the next track at the end of this one. */
    fun tick() {
        when {
            position + 1 < track.seconds -> position += 1
            repeat -> position = 0f
            else -> select(if (shuffle) index + 2 else index + 1)
        }
    }
}

@Composable
private fun rememberPlayback(): Playback {
    val playback = remember { Playback() }
    LaunchedEffect(playback.playing) {
        while (playback.playing) {
            delay(1000)
            playback.tick()
        }
    }
    return playback
}

private fun time(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

private const val QUEUE_WIDTH = 300

/** The window of a player: the cover, the controls, the volume and the queue. */
@Composable
fun MediaPlayer() {
    val playback = rememberPlayback()
    var volume by remember { mutableStateOf(55f) }
    var liked by remember { mutableStateOf(false) }
    val track = playback.track

    ShellWindow("Плеєр", Lucide.Music) {
        Column(spacing = 12, modifier = Modifier.hExpand()) {
            Cover(size = 200, icon = Lucide.Disc3, modifier = Modifier.align(h = Align.Center))
            Row(spacing = 8, modifier = Modifier.hExpand()) {
                Column(spacing = 2, modifier = Modifier.hExpand()) {
                    Label(track.title, align = 0f, ellipsize = true, modifier = Modifier.uFont(16).extraBold())
                    Label(track.artist, align = 0f, ellipsize = true, modifier = muted(13))
                }
                Toggle("Подобається", Lucide.Heart, liked) { liked = it }
            }
            Column(spacing = 2, modifier = Modifier.hExpand()) {
                USlider(
                    playback.position,
                    { playback.position = it },
                    accessibleLabel = "Позиція в треку",
                    range = 0f..track.seconds.toFloat(),
                    step = 1f,
                    size = USize.Sm,
                    valueText = { "${time(it.toInt())} з ${time(track.seconds)}" },
                    modifier = Modifier.hExpand(),
                )
                Row(modifier = Modifier.hExpand()) {
                    Label(time(playback.position.toInt()), modifier = muted(11))
                    Box(Modifier.weight())
                    Label(time(track.seconds), modifier = muted(11))
                }
            }
            Row(spacing = 8, modifier = Modifier.align(h = Align.Center)) {
                Toggle("Перемішати", Lucide.Shuffle, playback.shuffle) { playback.shuffle = it }
                Transport("Попередній", Lucide.SkipBack) { playback.select(playback.index - 1) }
                PlayButton(playback, USize.Lg)
                Transport("Наступний", Lucide.SkipForward) { playback.select(playback.index + 1) }
                Toggle("Повторювати", Lucide.Repeat, playback.repeat) { playback.repeat = it }
            }
            Row(spacing = 10, modifier = Modifier.hExpand()) {
                Icon(
                    Lucide.Volume2,
                    modifier = Modifier.align(v = Align.Center),
                    size = 16,
                    color = UTheme.tokens.colors.mutedForeground,
                )
                USlider(volume, { volume = it }, accessibleLabel = "Гучність плеєра", modifier = Modifier.hExpand())
            }
            USeparator(label = "черга")
            Column(spacing = 2, modifier = Modifier.hExpand()) {
                queue.forEachIndexed { index, item ->
                    val current = index == playback.index
                    PickRow(
                        item.title,
                        if (current) Lucide.Volume2 else Lucide.Music,
                        width = QUEUE_WIDTH,
                        onClick = {
                            playback.select(index)
                            playback.playing = true
                        },
                        subtitle = item.artist,
                        trailing = time(item.seconds),
                        picked = current,
                    )
                }
            }
        }
    }
}

/** The player as a strip: cover, title, the three buttons and how far the track is. */
@Composable
fun MiniPlayer() {
    val playback = rememberPlayback()
    val track = playback.track
    UCard(accessibleLabel = "Мініплеєр", modifier = Modifier.hExpand()) {
        Column(spacing = 8, modifier = Modifier.hExpand()) {
            Row(spacing = 10, modifier = Modifier.hExpand()) {
                Cover(size = 44, icon = Lucide.Music, modifier = Modifier.align(v = Align.Center))
                Column(spacing = 1, modifier = Modifier.hExpand().align(v = Align.Center)) {
                    Label(track.title, align = 0f, ellipsize = true, modifier = Modifier.extraBold())
                    Label(track.artist, align = 0f, ellipsize = true, modifier = muted())
                }
                Transport("Попередній", Lucide.SkipBack) { playback.select(playback.index - 1) }
                PlayButton(playback, USize.Md)
                Transport("Наступний", Lucide.SkipForward) { playback.select(playback.index + 1) }
            }
            UProgress(
                playback.position / track.seconds,
                accessibleLabel = "Позиція в треку",
                size = USize.Xs,
            )
        }
    }
}

/** A made-up cover: the colours of the theme and an icon. */
@Composable
private fun Cover(size: Int, icon: IconRef, modifier: Modifier = Modifier) {
    val tokens = UTheme.tokens
    Box(
        Modifier
            .size(size, size)
            .gradient(tokens.colors.info, tokens.colors.success, angleDeg = 135f)
            .radius(tokens.radius.lg)
            .semantics(Semantics(role = Role.Img, label = "Обкладинка"))
            .then(modifier),
    ) {
        // Expands downwards only: expanding sideways would widen the cover itself in a row.
        Icon(icon, modifier = Modifier.vExpand(), size = size / 2, color = tokens.colors.infoForeground)
    }
}

@Composable
private fun PlayButton(playback: Playback, size: USize) {
    UButton(
        onClick = { playback.playing = !playback.playing },
        size = size,
        leadingIcon = if (playback.playing) Lucide.Pause else Lucide.Play,
        accessibleLabel = if (playback.playing) "Пауза" else "Грати",
        modifier = Modifier.align(v = Align.Center),
    )
}

@Composable
private fun Transport(label: String, icon: IconRef, onClick: () -> Unit) {
    UButton(
        onClick = onClick,
        variant = UVariant.Ghost,
        color = UColor.Neutral,
        leadingIcon = icon,
        accessibleLabel = label,
        modifier = Modifier.align(v = Align.Center),
    )
}

/** An icon button that stays pressed. */
@Composable
private fun Toggle(label: String, icon: IconRef, on: Boolean, onToggle: (Boolean) -> Unit) {
    UButton(
        onClick = { onToggle(!on) },
        variant = if (on) UVariant.Soft else UVariant.Ghost,
        color = if (on) UColor.Primary else UColor.Neutral,
        leadingIcon = icon,
        accessibleLabel = label,
        modifier = Modifier
            .align(v = Align.Center)
            .semantics(Semantics(pressed = if (on) Tristate.True else Tristate.False)),
    )
}
