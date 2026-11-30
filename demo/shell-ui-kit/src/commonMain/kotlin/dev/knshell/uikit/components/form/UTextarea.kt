package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Button
import dev.knshell.compose.FocusRequester
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Scroll
import dev.knshell.compose.Semantics
import dev.knshell.compose.Stack
import dev.knshell.compose.TextArea
import dev.knshell.compose.align
import dev.knshell.compose.enabled
import dev.knshell.compose.entryStyle
import dev.knshell.compose.focusRequester
import dev.knshell.compose.focusable
import dev.knshell.compose.glow
import dev.knshell.compose.hExpand
import dev.knshell.compose.height
import dev.knshell.compose.minWidth
import dev.knshell.compose.onFocusChange
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.uikit.a11y.LocalUField
import dev.knshell.uikit.a11y.uFieldControl
import dev.knshell.uikit.a11y.uInvalid
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariantStyle
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uDimmed
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uVariant
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UTextarea] an application can restyle. */
data class UTextareaUi(
    /** The frame: the bordered box around the text. */
    val base: Modifier = Modifier,
    /** The placeholder text shown while the value is empty. */
    val placeholder: Modifier = Modifier,
    /** The text area, applied before the [UTextarea] modifier. */
    val input: Modifier = Modifier,
)

data class UTextareaDefaults(
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    val ui: UTextareaUi = UTextareaUi(),
) : UComponentDefaults

/** The textarea defaults of the current theme. */
@Composable
fun uTextareaDefaults(): UTextareaDefaults = UTheme.config.find() ?: UTextareaDefaults()

/** Width of the text area, before the padding and the border of the frame. */
private const val MIN_TEXT_WIDTH = 240

/**
 * A text field of several lines, [rows] lines tall; longer text scrolls inside it. Enter starts a new
 * line and Tab leaves the field. [placeholder] is shown while [value] is empty; a click on it moves the
 * focus into the field. Inside a `UFormField` the field takes its name from there; elsewhere
 * [accessibleLabel] names it, else its placeholder.
 */
@Composable
fun UTextarea(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    rows: Int = 3,
    placeholder: String = "",
    color: UColor = uTextareaDefaults().color,
    size: USize = uTextareaDefaults().size,
    disabled: Boolean = false,
    invalid: Boolean = false,
    accessibleLabel: String? = null,
    ui: UTextareaUi = UTextareaUi(),
) {
    require(rows >= 1) { "rows $rows is below 1" }
    val tokens = UTheme.tokens
    // With no name and no field around it to give one, the placeholder names the text area.
    val unnamed = placeholder.takeIf { LocalUField.current == null && it.isNotBlank() }
    val themed = uTextareaDefaults().ui
    val set = tokens.colors.colorSet(color)
    val metrics = size.metrics
    val invalidLook = uInvalid(invalid)
    var focused by remember { mutableStateOf(false) }
    val border = when {
        invalidLook -> tokens.colors.destructive
        focused -> set.fill
        else -> tokens.colors.input
    }
    val clear = tokens.colors.card.withAlpha(0f)

    // Inside a form field the field's own requester, so that the label focuses the same text area.
    val field = LocalUField.current
    val own = remember { FocusRequester() }
    val requester = field?.control ?: own

    // One line of text is about one and a half font sizes tall.
    val bodyHeight = rows * (metrics.fontSize * 3 / 2)

    Stack(
        modifier = Modifier
            .uFill(tokens.colors.card, border = border, radius = tokens.radius.md)
            .minWidth(MIN_TEXT_WIDTH)
            .padding(horizontal = metrics.paddingX, vertical = metrics.gap)
            .onFocusChange { focused = it }
            // A second line inside the border marks the field the keyboard is in.
            .then(if (focused) Modifier.glow(border, blur = 0, spread = 1) else Modifier)
            .uDimmed(disabled)
            .then(themed.base)
            .then(ui.base),
    ) {
        Scroll(modifier = Modifier.height(bodyHeight)) {
            TextArea(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .uFieldControl(
                        Semantics(
                            role = Role.TextBox,
                            label = accessibleLabel ?: unnamed,
                            disabled = true.takeIf { disabled },
                            invalid = true.takeIf { invalid },
                        ),
                    )
                    .then(if (field == null) Modifier.focusRequester(own) else Modifier)
                    .hExpand()
                    .enabled(!disabled)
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
                    .then(themed.input)
                    .then(ui.input)
                    .then(modifier),
            )
        }
        // The text area has no placeholder, so it is drawn over the empty field. A plain label would
        // take the clicks that belong to the text area, so the placeholder is a button that only
        // moves the focus into the field. It is not a Tab stop and is hidden from assistive technology.
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Button(
                modifier = Modifier
                    .align(h = Align.Start, v = Align.Start)
                    .focusable(false)
                    .semantics(Semantics(hidden = true))
                    .uVariant(
                        UVariantStyle(clear, tokens.colors.mutedForeground, clear, clear, clear),
                        radius = 0,
                    )
                    .padding(all = 0)
                    .then(themed.placeholder)
                    .then(ui.placeholder),
                onClick = { if (!disabled) requester.requestFocus() },
            ) {
                Label(placeholder, align = 0f, modifier = Modifier.uFont(metrics.fontSize))
            }
        }
    }
}
