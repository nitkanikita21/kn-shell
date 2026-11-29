package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import dev.knshell.compose.Align
import dev.knshell.compose.Column
import dev.knshell.compose.FocusRequester
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.SemanticsRef
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.compose.onClick
import dev.knshell.compose.padding
import dev.knshell.compose.pointerCursor
import dev.knshell.compose.semanticsRef
import dev.knshell.uikit.a11y.LocalUField
import dev.knshell.uikit.a11y.UFieldContext
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [USettingGroup] an application can restyle. */
data class USettingGroupUi(
    /** The whole group. */
    val base: Modifier = Modifier,
    /** The heading over the card. */
    val heading: Modifier = Modifier,
    /** The card the settings sit in. */
    val card: Modifier = Modifier,
)

data class USettingGroupDefaults(
    val ui: USettingGroupUi = USettingGroupUi(),
) : UComponentDefaults

/** The setting group defaults of the current theme. */
@Composable
fun uSettingGroupDefaults(): USettingGroupDefaults = UTheme.config.find() ?: USettingGroupDefaults()

/** Slots of [USettingRow] an application can restyle. */
data class USettingRowUi(
    /** The whole row. */
    val base: Modifier = Modifier,
    /** The name of the setting, on the left. */
    val title: Modifier = Modifier,
    /** The help text under the name. */
    val description: Modifier = Modifier,
)

data class USettingRowDefaults(
    val ui: USettingRowUi = USettingRowUi(),
) : UComponentDefaults

/** The setting row defaults of the current theme. */
@Composable
fun uSettingRowDefaults(): USettingRowDefaults = UTheme.config.find() ?: USettingRowDefaults()

/** Space between the rows of a group, and between the heading and the card. */
private const val GROUP_SPACING = 8
private const val HEADING_SPACING = 6
private const val DESCRIPTION_FONT_SIZE = 12
private const val HEADING_FONT_SIZE = 12

/**
 * Settings that belong together: a muted bold heading over a card. The card is a named group for a
 * screen reader, named by [title]. The rows go in [content]; a [USeparator] between them is the
 * caller's to place.
 */
@Composable
fun USettingGroup(
    title: String,
    modifier: Modifier = Modifier,
    ui: USettingGroupUi = USettingGroupUi(),
    content: @Composable () -> Unit,
) {
    val tokens = UTheme.tokens
    val themed = uSettingGroupDefaults().ui

    Column(
        spacing = HEADING_SPACING,
        modifier = Modifier
            .hExpand()
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        Label(
            title,
            align = 0f,
            modifier = Modifier
                .uTextColor(tokens.colors.mutedForeground)
                .uFont(HEADING_FONT_SIZE)
                .extraBold()
                .then(themed.heading)
                .then(ui.heading),
        )
        UCard(
            accessibleLabel = title,
            modifier = Modifier.hExpand().then(themed.card).then(ui.card),
        ) {
            Column(spacing = GROUP_SPACING, modifier = Modifier.hExpand()) { content() }
        }
    }
}

/**
 * One setting: its [title] and an optional wrapped [description] on the left, the [control] that
 * changes it on the right. The control is part of a field: it takes the title as its name and the
 * description as its help text, through `Modifier.uFieldControl`, as a control in a `UFormField` does.
 * A click on the title moves the focus to the control.
 */
@Composable
fun USettingRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    ui: USettingRowUi = USettingRowUi(),
    control: @Composable () -> Unit,
) {
    val tokens = UTheme.tokens
    val themed = uSettingRowDefaults().ui
    val titleRef = remember { SemanticsRef() }
    val descriptionRef = remember { SemanticsRef() }
    val controlFocus = remember { FocusRequester() }
    val context = UFieldContext(
        label = titleRef,
        message = descriptionRef,
        control = controlFocus,
        hasMessage = description != null,
        invalid = false,
        required = false,
    )

    Row(
        spacing = 16,
        modifier = Modifier
            .hExpand()
            .padding(horizontal = 0, vertical = 2)
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        Column(spacing = 2, modifier = Modifier.hExpand().align(v = Align.Center)) {
            Label(
                title,
                align = 0f,
                modifier = Modifier
                    .semanticsRef(titleRef)
                    .onClick { controlFocus.requestFocus() }
                    .pointerCursor()
                    .then(themed.title)
                    .then(ui.title),
            )
            description?.let {
                Label(
                    it,
                    align = 0f,
                    wrap = true,
                    modifier = Modifier
                        .semanticsRef(descriptionRef)
                        .uFont(DESCRIPTION_FONT_SIZE)
                        .uTextColor(tokens.colors.mutedForeground)
                        .then(themed.description)
                        .then(ui.description),
                )
            }
        }
        Row(spacing = 8, modifier = Modifier.align(h = Align.End, v = Align.Center)) {
            CompositionLocalProvider(LocalUField provides context) { control() }
        }
    }
}
