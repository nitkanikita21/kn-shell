// ---------------------------------------------------------------------------
// The widgets of args: headings, paragraphs and one control per arg, bound to its live value. The
// args of a story and the controls of the surroundings look and work the same.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.ArgItem
import dev.knshell.atlas.core.arg.LiveArgs
import dev.knshell.atlas.core.arg.colorOf
import dev.knshell.atlas.core.arg.hexOf
import dev.knshell.compose.Align
import dev.knshell.compose.Button
import dev.knshell.compose.Color
import dev.knshell.compose.Column
import dev.knshell.compose.DropDown
import dev.knshell.compose.Entry
import dev.knshell.compose.Flow
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.Slider
import dev.knshell.compose.Switch
import dev.knshell.compose.Tristate
import dev.knshell.compose.align
import dev.knshell.compose.background
import dev.knshell.compose.bold
import dev.knshell.compose.border
import dev.knshell.compose.fillWidth
import dev.knshell.compose.hExpand
import dev.knshell.compose.minSize
import dev.knshell.compose.minWidth
import dev.knshell.compose.padding
import dev.knshell.compose.radius
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.compose.textColor
import dev.knshell.compose.weight
import kotlin.math.abs
import kotlin.math.roundToInt

/** Longest line of an explanation before it wraps, so that it does not widen the panel. */
private const val DOCS_CHARS = 34

private const val SWATCH = 20

/** [items] in the order of their declaration; the control of an arg is tagged `<tag>:<name>`. */
@Composable
internal fun ArgControls(items: List<ArgItem>, live: LiveArgs, tag: String) {
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        items.forEach { item ->
            key(item) {
                when (item) {
                    is ArgItem.Control -> ArgBlock(item.arg, live, "$tag:${item.arg.name}")
                    is ArgItem.Section -> Column(spacing = 2, modifier = Modifier.hExpand()) {
                        Label(item.title, align = 0f, modifier = with(AtlasTheme) { Modifier.themedText().bold() })
                        item.docs?.let { Explanation(it) }
                    }
                    is ArgItem.Docs -> Explanation(item.text)
                }
            }
        }
    }
}

/** Dim text that explains what is beside it, wrapped to the panel. */
@Composable
internal fun Explanation(text: String, modifier: Modifier = Modifier) {
    Label(text, align = 0f, wrap = true, maxWidthChars = DOCS_CHARS, modifier = dimLabel.then(modifier))
}

private val dimLabel: Modifier
    get() = with(AtlasTheme) { Modifier.themedText().textColor(dim, transitionMs = 0) }

private val valueLabel: Modifier
    get() = with(AtlasTheme) { Modifier.minWidth(36).themedText() }

@Suppress("UNCHECKED_CAST")
@Composable
private fun ArgBlock(arg: Arg<*>, live: LiveArgs, tag: String) {
    Column(spacing = 4, modifier = Modifier.hExpand()) {
        Label(arg.title, align = 0f, modifier = dimLabel)
        when (arg) {
            is Arg.Text -> TextControl(arg, live, tag)
            is Arg.Flag -> FlagControl(arg, live, tag)
            is Arg.Choice<*> -> ChoiceControl(arg as Arg.Choice<Any?>, live, tag)
            is Arg.IntNum -> IntControl(arg, live, tag)
            is Arg.FloatNum -> FloatControl(arg, live, tag)
            is Arg.Paint -> ColorControl(arg, live, tag)
        }
        arg.hint?.let { Explanation(it) }
    }
}

@Composable
private fun TextControl(arg: Arg.Text, live: LiveArgs, tag: String) {
    Entry(
        value = live[arg],
        modifier = with(AtlasTheme) { Modifier.hExpand().themedEntry() }.testTag(tag),
        onValueChange = { live.set(arg, it) },
    )
}

@Composable
private fun FlagControl(arg: Arg.Flag, live: LiveArgs, tag: String) {
    Switch(
        checked = live[arg],
        modifier = with(AtlasTheme) { Modifier.themedSwitch() }.align(h = Align.Start).testTag(tag),
        onCheckedChange = { live.set(arg, it) },
    )
}

@Composable
private fun <E> ChoiceControl(arg: Arg.Choice<E>, live: LiveArgs, tag: String) {
    val options = arg.options
    val current = live[arg]
    DropDown(
        items = options.map { it.toString() },
        selected = options.indexOf(current),
        modifier = with(AtlasTheme) { Modifier.hExpand().themedDropDown() }.testTag(tag),
        onSelect = { index -> live.set(arg, options[index]) },
    )
}

@Composable
private fun IntControl(arg: Arg.IntNum, live: LiveArgs, tag: String) {
    val value = live[arg]
    val range = arg.range
    Row(spacing = 8, modifier = Modifier.fillWidth()) {
        // GTK requires min < max: a single-value range shows only the value.
        if (range.first < range.last) {
            Slider(
                value = value.toFloat(),
                min = range.first.toFloat(),
                max = range.last.toFloat(),
                step = 1f,
                modifier = with(AtlasTheme) { Modifier.hExpand().weight(1.0).themedSlider() }.testTag(tag),
                onValueChange = { live.set(arg, it.roundToInt()) },
            )
        }
        Label(value.toString(), modifier = valueLabel)
    }
}

@Composable
private fun FloatControl(arg: Arg.FloatNum, live: LiveArgs, tag: String) {
    val value = live[arg]
    val start = arg.range.start
    val end = arg.range.endInclusive
    Row(spacing = 8, modifier = Modifier.fillWidth()) {
        // GTK requires min < max: a single-value range shows only the value.
        if (start < end) {
            Slider(
                value = value,
                min = start,
                max = end,
                step = (end - start) / 100f,
                modifier = with(AtlasTheme) { Modifier.hExpand().weight(1.0).themedSlider() }.testTag(tag),
                onValueChange = { live.set(arg, it) },
            )
        }
        Label(formatTwoDecimals(value), modifier = valueLabel)
    }
}

/** The swatches of the declaration and a field for any other colour, tagged [tag]. */
@Composable
private fun ColorControl(arg: Arg.Paint, live: LiveArgs, tag: String) {
    val value = live[arg]
    // What is typed stays until it names a colour, or the value changes from elsewhere.
    var typed by remember(value) { mutableStateOf(hexOf(value)) }
    Column(spacing = 6, modifier = Modifier.hExpand()) {
        if (arg.swatches.isNotEmpty()) {
            Flow(spacing = 6, modifier = Modifier.hExpand()) {
                arg.swatches.forEach { swatch ->
                    key(swatch) {
                        Swatch(swatch, chosen = hexOf(swatch) == hexOf(value), tag = "$tag:${hexOf(swatch)}") {
                            live.set(arg, swatch)
                        }
                    }
                }
            }
        }
        Row(spacing = 8, modifier = Modifier.hExpand()) {
            Swatch(value, chosen = false, tag = "$tag:shown") {}
            Entry(
                value = typed,
                modifier = with(AtlasTheme) { Modifier.hExpand().themedEntry() }.testTag(tag),
                onValueChange = { text ->
                    typed = text
                    colorOf(text)?.let { live.set(arg, it) }
                },
            )
        }
    }
}

@Composable
private fun Swatch(color: Color, chosen: Boolean, tag: String, onPick: () -> Unit) {
    Button(
        modifier = Modifier
            .background(color, radius = AtlasTheme.RADIUS, transitionMs = 0)
            .border(if (chosen) AtlasTheme.fg else AtlasTheme.line2, width = 2)
            .radius(AtlasTheme.RADIUS)
            .padding(all = 0)
            .minSize(SWATCH, SWATCH)
            .align(h = Align.Start, v = Align.Center)
            .semantics(Semantics(label = hexOf(color), pressed = if (chosen) Tristate.True else Tristate.False))
            .testTag(tag),
        onClick = onPick,
    ) {}
}

/** Fixed two-decimal text without String.format (unavailable in Kotlin/Native). */
private fun formatTwoDecimals(v: Float): String {
    val hundredths = (abs(v) * 100f).roundToInt()
    val sign = if (v < 0f && hundredths != 0) "-" else ""
    val whole = hundredths / 100
    val fraction = (hundredths % 100).toString().padStart(2, '0')
    return "$sign$whole.$fraction"
}
