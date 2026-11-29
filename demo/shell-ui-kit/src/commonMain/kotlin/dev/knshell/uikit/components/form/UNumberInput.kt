package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Entry
import dev.knshell.compose.Key
import dev.knshell.compose.KeyEvent
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.enabled
import dev.knshell.compose.entryStyle
import dev.knshell.compose.focusable
import dev.knshell.compose.glow
import dev.knshell.compose.hExpand
import dev.knshell.compose.minHeight
import dev.knshell.compose.minWidth
import dev.knshell.compose.onFocusChange
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.a11y.LocalUField
import dev.knshell.uikit.a11y.uFieldControl
import dev.knshell.uikit.a11y.uInvalid
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uDimmed
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UNumberInput] an application can restyle. */
data class UNumberInputUi(
    /** The bordered row around the two buttons and the number. */
    val base: Modifier = Modifier,
    /** Each of the two step buttons. */
    val button: Modifier = Modifier,
    /** The number entry, applied before the [UNumberInput] modifier. */
    val input: Modifier = Modifier,
)

data class UNumberInputDefaults(
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    /** Accessible name of the button that lowers the value. */
    val decreaseLabel: String = "Decrease",
    /** Accessible name of the button that raises the value. */
    val increaseLabel: String = "Increase",
    val ui: UNumberInputUi = UNumberInputUi(),
) : UComponentDefaults

/** The number input defaults of the current theme. */
@Composable
fun uNumberInputDefaults(): UNumberInputDefaults = UTheme.config.find() ?: UNumberInputDefaults()

/** Width of the number, before the padding and the border of the field. */
private const val MIN_NUMBER_WIDTH = 64

/** How many steps Page Up and Page Down move. */
private const val PAGE_STEPS = 10

/**
 * A whole number with a minus button, the number itself and a plus button. The number is clamped to
 * [min]..[max] and the buttons move it by [step].
 *
 * The number takes the keyboard focus, and the buttons are not Tab stops. Up and Down move by [step],
 * Page Up and Page Down by ten steps, Home and End go to [min] and [max]. Typed text is applied as
 * soon as it reads as a whole number in range; until then the field keeps the text, and Enter puts
 * the value back into it. Inside a `UFormField` the field takes its name from there; elsewhere
 * [accessibleLabel] is required.
 */
@Composable
fun UNumberInput(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    min: Int = 0,
    max: Int = 100,
    step: Int = 1,
    color: UColor = uNumberInputDefaults().color,
    size: USize = uNumberInputDefaults().size,
    disabled: Boolean = false,
    accessibleLabel: String? = null,
    ui: UNumberInputUi = UNumberInputUi(),
) {
    require(min <= max) { "min $min is above max $max" }
    require(step > 0) { "step $step is not positive" }
    require(accessibleLabel != null || LocalUField.current != null) {
        "a UNumberInput outside a UFormField needs an accessibleLabel"
    }
    val tokens = UTheme.tokens
    val defaults = uNumberInputDefaults()
    val themed = defaults.ui
    val set = tokens.colors.colorSet(color)
    val metrics = size.metrics
    val shown = value.coerceIn(min, max)
    // The text in the field. It follows the value whenever the value changes.
    var text by remember(shown) { mutableStateOf(shown.toString()) }
    var focused by remember { mutableStateOf(false) }
    // Wrong when the field around it says so.
    val invalid = uInvalid(false)
    val border = when {
        invalid -> tokens.colors.destructive
        focused -> set.fill
        else -> tokens.colors.input
    }
    val clear = tokens.colors.card.withAlpha(0f)

    // Shows and reports [next], clamped to the range.
    fun setNumber(next: Long) {
        val inRange = next.coerceIn(min.toLong(), max.toLong()).toInt()
        text = inRange.toString()
        if (inRange != shown) onValueChange(inRange)
    }

    val keyHandler: (KeyEvent) -> Boolean = handler@{ event ->
        if (event.ctrl || event.alt || event.meta) return@handler false
        val delta: Long? = when (event.key) {
            Key.Up -> step.toLong()
            Key.Down -> -step.toLong()
            Key.PageUp -> PAGE_STEPS * step.toLong()
            Key.PageDown -> -PAGE_STEPS * step.toLong()
            else -> null
        }
        when {
            delta != null -> {
                setNumber(shown.toLong() + delta)
                true
            }
            event.key == Key.Home -> {
                setNumber(min.toLong())
                true
            }
            event.key == Key.End -> {
                setNumber(max.toLong())
                true
            }
            // Enter puts the value back, over text that does not read as a number in range.
            event.key == Key.Enter -> {
                text = shown.toString()
                true
            }
            else -> false
        }
    }

    Row(
        spacing = tokens.spacing.xs,
        modifier = Modifier
            .uFill(tokens.colors.card, border = border, radius = tokens.radius.md)
            .minHeight(metrics.height - 2)
            .padding(horizontal = tokens.spacing.xs)
            .onFocusChange { focused = it }
            // A second line inside the border marks the field the keyboard is in.
            .then(if (focused) Modifier.glow(border, blur = 0, spread = 1) else Modifier)
            .then(themed.base)
            .then(ui.base),
    ) {
        UButton(
            leadingIcon = Lucide.Minus,
            onClick = { setNumber(shown.toLong() - step) },
            variant = UVariant.Ghost,
            color = color,
            size = size,
            disabled = disabled || shown <= min,
            accessibleLabel = defaults.decreaseLabel,
            // Not a Tab stop: the number is the one stop, the arrows and the buttons are its helpers.
            modifier = Modifier.focusable(false).then(themed.button).then(ui.button),
        )
        Entry(
            value = text,
            onValueChange = { typed ->
                text = typed
                val number = typed.toIntOrNull()
                if (number != null && number in min..max && number != shown) onValueChange(number)
            },
            modifier = Modifier
                .uFieldControl(
                    Semantics(
                        role = Role.SpinButton,
                        label = accessibleLabel,
                        disabled = true.takeIf { disabled },
                        valueNow = shown.toDouble(),
                        valueMin = min.toDouble(),
                        valueMax = max.toDouble(),
                    ),
                )
                .minWidth(MIN_NUMBER_WIDTH)
                .hExpand()
                .enabled(!disabled)
                .uDimmed(disabled)
                .uFont(metrics.fontSize)
                .entryStyle(
                    textColor = tokens.colors.foreground,
                    caretColor = set.fill,
                    selectionBackground = set.fill,
                    selectionColor = set.onFill,
                    transitionMs = tokens.motion.themeMs,
                    placeholderColor = tokens.colors.mutedForeground,
                )
                .uFill(clear)
                .onKey(capture = true, handler = keyHandler)
                .then(themed.input)
                .then(ui.input)
                .then(modifier),
        )
        UButton(
            leadingIcon = Lucide.Plus,
            onClick = { setNumber(shown.toLong() + step) },
            variant = UVariant.Ghost,
            color = color,
            size = size,
            disabled = disabled || shown >= max,
            accessibleLabel = defaults.increaseLabel,
            modifier = Modifier.focusable(false).then(themed.button).then(ui.button),
        )
    }
}
