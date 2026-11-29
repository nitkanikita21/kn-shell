// ---------------------------------------------------------------------------
// Indicators of the machine: a window with a tile per resource and the busiest processes, and the
// short form a bar shows. The readings are made up; a switch makes them move.
// ---------------------------------------------------------------------------

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Box
import dev.knshell.compose.Canvas
import dev.knshell.compose.Color
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.compose.minWidth
import dev.knshell.compose.onHover
import dev.knshell.compose.onPointerMove
import dev.knshell.compose.semantics
import dev.knshell.compose.weight
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.components.element.UCardVariant
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.feedback.UProgress
import dev.knshell.uikit.components.form.USwitch
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UTheme
import kn.gtk.cairo_arc
import kn.gtk.cairo_close_path
import kn.gtk.cairo_fill
import kn.gtk.cairo_line_to
import kn.gtk.cairo_move_to
import kn.gtk.cairo_set_line_width
import kn.gtk.cairo_set_source_rgba
import kn.gtk.cairo_stroke
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val SAMPLES = 40
private const val CHART_WIDTH = 232
private const val CHART_HEIGHT = 44

/** Above these shares of its range a reading is worth a look, and then a warning. */
private const val BUSY = 0.65f
private const val CRITICAL = 0.85f

/** One resource of the machine. Its readings swing around [base] by [swing], both shares of [max]. */
private class Resource(
    val name: String,
    val detail: String,
    val icon: IconRef,
    val base: Float,
    val swing: Float,
    val max: Float,
    val format: (Float) -> String,
) {
    /** The last [SAMPLES] readings at [tick], oldest first, each a share of [max]. */
    fun history(tick: Int): List<Float> = List(SAMPLES) { index ->
        val at = index + tick
        val wave = sin(at * 0.27 + name.length) * 0.7 + sin(at * 0.83) * 0.3
        (base + swing * wave.toFloat()).coerceIn(0f, 1f)
    }

    fun text(share: Float): String = format(share * max)
}

private fun percent(value: Float) = "${value.roundToInt()} %"

private fun oneDecimal(value: Float): String {
    val tenths = (value * 10).roundToInt()
    return "${tenths / 10},${tenths % 10}"
}

private val resources = listOf(
    Resource("Процесор", "16 потоків · 4,2 ГГц", Lucide.Cpu, 0.34f, 0.22f, 100f, ::percent),
    Resource("Відеокарта", "8 ГБ · 120 Вт", Lucide.Gpu, 0.72f, 0.12f, 100f, ::percent),
    Resource("Пам'ять", "з 32 ГБ", Lucide.MemoryStick, 0.56f, 0.03f, 32f) { "${oneDecimal(it)} ГБ" },
    Resource("Температура", "вентилятори 1400 об/хв", Lucide.Thermometer, 0.88f, 0.04f, 100f) {
        "${it.roundToInt()} °C"
    },
    Resource("Мережа: прийом", "шкала до 20 МБ/с", Lucide.ArrowDown, 0.22f, 0.18f, 20f) { "${oneDecimal(it)} МБ/с" },
    Resource("Мережа: віддача", "шкала до 20 МБ/с", Lucide.ArrowUp, 0.07f, 0.05f, 20f) { "${oneDecimal(it)} МБ/с" },
)

private class Process(val name: String, val cpu: Int, val memory: String)

private val processes = listOf(
    Process("compositor", 6, "412 МБ"),
    Process("browser", 18, "2,9 ГБ"),
    Process("gradle", 41, "3,6 ГБ"),
    Process("terminal", 2, "96 МБ"),
)

/** The cores of the processor, each a share of its time. */
private fun cores(tick: Int): List<Float> =
    List(8) { core -> (0.35f + 0.3f * sin((tick + core * 3) * 0.6 + core).toFloat()).coerceIn(0.03f, 1f) }

/** The window of the machine's indicators. */
@Composable
fun SystemMonitor() {
    var live by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var closed by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(live) {
        while (live) {
            delay(1000)
            tick++
        }
    }
    ShellWindow(
        "Системний монітор",
        Lucide.Activity,
        actions = { USwitch(live, { live = it }, label = "Живі дані", size = USize.Sm) },
    ) {
        Column(spacing = 12, modifier = Modifier.hExpand()) {
            resources.chunked(3).forEach { row ->
                Row(spacing = 12, homogeneous = true, modifier = Modifier.hExpand()) {
                    row.forEach { StatTile(it, tick) }
                }
            }
            USeparator(label = "ядра")
            cores(tick).chunked(4).forEachIndexed { half, row ->
                Row(spacing = 16, homogeneous = true, modifier = Modifier.hExpand()) {
                    row.forEachIndexed { index, share ->
                        val core = half * 4 + index + 1
                        Row(spacing = 8, modifier = Modifier.hExpand()) {
                            Label("$core", modifier = muted(11).width(14))
                            // Four to a row, so narrower than a bar is by default.
                            UProgress(
                                share,
                                accessibleLabel = "Ядро $core",
                                size = USize.Sm,
                                modifier = Modifier.minWidth(60),
                            )
                            Label(percent(share * 100), align = 1f, modifier = muted(11).width(40))
                        }
                    }
                }
            }
            USeparator(label = "процеси")
            Column(spacing = 4, modifier = Modifier.hExpand()) {
                ProcessLine("Назва", "CPU", "Пам'ять", muted(11).extraBold(), onEnd = null)
                processes.filterNot { it.name in closed }.forEach { process ->
                    ProcessLine(process.name, "${process.cpu} %", process.memory, Modifier.uFont(13)) {
                        closed = closed + process.name
                    }
                }
                if (closed.isNotEmpty()) {
                    UButton(
                        "Повернути завершені",
                        onClick = { closed = emptySet() },
                        variant = UVariant.Link,
                        size = USize.Sm,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProcessLine(name: String, cpu: String, memory: String, text: Modifier, onEnd: (() -> Unit)?) {
    Row(spacing = 12, modifier = Modifier.hExpand()) {
        Label(name, align = 0f, modifier = text.hExpand().align(v = Align.Center))
        Label(cpu, align = 1f, modifier = text.width(60).align(v = Align.Center))
        Label(memory, align = 1f, modifier = text.width(80).align(v = Align.Center))
        if (onEnd == null) {
            Box(Modifier.width(28))
        } else {
            UButton(
                onClick = onEnd,
                variant = UVariant.Ghost,
                color = UColor.Error,
                size = USize.Xs,
                leadingIcon = Lucide.X,
                accessibleLabel = "Завершити $name",
                modifier = Modifier.width(26),
            )
        }
    }
}

/**
 * A resource: its reading now, how much of its range that is and how it went. The pointer over the
 * line reads an earlier moment. A high reading is named in words as well as coloured.
 */
@Composable
private fun StatTile(resource: Resource, tick: Int) {
    val tokens = UTheme.tokens
    val history = resource.history(tick)
    var pointed by remember { mutableStateOf<Int?>(null) }
    val now = history.last()
    val color = when {
        now >= CRITICAL -> UColor.Error
        now >= BUSY -> UColor.Warning
        else -> UColor.Primary
    }
    UCard(accessibleLabel = resource.name, variant = UCardVariant.Subtle, modifier = Modifier.hExpand()) {
        Column(spacing = 8, modifier = Modifier.hExpand()) {
            Row(spacing = 8, modifier = Modifier.hExpand()) {
                Icon(
                    resource.icon,
                    modifier = Modifier.align(v = Align.Center),
                    size = 14,
                    color = tokens.colors.mutedForeground,
                )
                Label(resource.name, align = 0f, ellipsize = true, modifier = muted().hExpand())
                when (color) {
                    UColor.Error -> UBadge("Гаряче", color = color, leadingIcon = Lucide.TriangleAlert, size = USize.Xs)
                    UColor.Warning -> UBadge("Високо", color = color, leadingIcon = Lucide.ArrowUp, size = USize.Xs)
                    else -> Unit
                }
            }
            Label(resource.text(now), align = 0f, modifier = Modifier.uFont(24).extraBold())
            UProgress(now, accessibleLabel = resource.name, color = color, size = USize.Sm)
            Sparkline(
                history,
                tokens.colors.primaryText,
                label = "${resource.name} за останні $SAMPLES секунд",
                pointed = pointed,
                modifier = Modifier
                    .onPointerMove { x, _ ->
                        pointed = (x / CHART_WIDTH * (SAMPLES - 1)).roundToInt().coerceIn(0, SAMPLES - 1)
                    }
                    .onHover(onExit = { pointed = null }),
            )
            val moment = pointed
            Label(
                if (moment == null) {
                    resource.detail
                } else {
                    "${SAMPLES - 1 - moment} с тому: ${resource.text(history[moment])}"
                },
                align = 0f,
                ellipsize = true,
                modifier = muted(11),
            )
        }
    }
}

/** One series as a line over a faint fill, with a dot on the [pointed] sample or on the last one. */
@Composable
private fun Sparkline(
    values: List<Float>,
    color: Color,
    label: String,
    pointed: Int?,
    modifier: Modifier = Modifier,
) {
    val wash = color.withAlpha(0.12f)
    Canvas(
        CHART_WIDTH,
        CHART_HEIGHT,
        modifier = Modifier.semantics(Semantics(role = Role.Img, label = label)).then(modifier),
    ) { cairo, width, height ->
        // Room for the dot at the edges.
        val inset = 4.0
        val step = (width - 2 * inset) / (values.size - 1)
        fun x(index: Int) = inset + index * step
        fun y(index: Int) = inset + (1 - values[index]) * (height - 2 * inset)
        fun paint(paint: Color) = cairo_set_source_rgba(
            cairo, paint.r / 255.0, paint.g / 255.0, paint.b / 255.0, paint.alpha.toDouble(),
        )

        cairo_move_to(cairo, x(0), height.toDouble())
        values.indices.forEach { cairo_line_to(cairo, x(it), y(it)) }
        cairo_line_to(cairo, x(values.lastIndex), height.toDouble())
        cairo_close_path(cairo)
        paint(wash)
        cairo_fill(cairo)

        cairo_move_to(cairo, x(0), y(0))
        values.indices.forEach { cairo_line_to(cairo, x(it), y(it)) }
        cairo_set_line_width(cairo, 2.0)
        paint(color)
        cairo_stroke(cairo)

        val marked = pointed ?: values.lastIndex
        cairo_arc(cairo, x(marked), y(marked), 3.5, 0.0, 2 * PI)
        cairo_fill(cairo)
    }
}

/** The same readings as a bar has room for: an icon and a number each. */
@Composable
fun BarIndicators() {
    UCard(accessibleLabel = "Індикатори", modifier = Modifier.hExpand()) {
        Column(spacing = 10, modifier = Modifier.hExpand()) {
            Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
                resources.take(4).forEach { resource ->
                    val now = resource.history(0).last()
                    UBadge(
                        resource.text(now),
                        leadingIcon = resource.icon,
                        color = when {
                            now >= CRITICAL -> UColor.Error
                            now >= BUSY -> UColor.Warning
                            else -> UColor.Neutral
                        },
                    )
                }
            }
            Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
                UBadge("1,4 МБ/с", leadingIcon = Lucide.ArrowDown, color = UColor.Neutral, variant = UVariant.Outline)
                UBadge("0,3 МБ/с", leadingIcon = Lucide.ArrowUp, color = UColor.Neutral, variant = UVariant.Outline)
                UBadge("214 ГБ вільно", leadingIcon = Lucide.HardDrive, color = UColor.Neutral, variant = UVariant.Outline)
                Box(Modifier.weight())
            }
        }
    }
}
