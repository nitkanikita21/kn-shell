// ---------------------------------------------------------------------------
// What a tooltip tells the control it is around: its text, which names a control that shows none.
// ---------------------------------------------------------------------------

package dev.knshell.uikit.overlay

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The text of the tooltip around a control. */
internal class UTooltipName(val text: String) {
    /** Whether the control took the text as its name: it is then not its description as well. */
    var taken by mutableStateOf(false)
}

/** The tooltip around the current place, or `null` outside the trigger of one. */
internal val LocalUTooltipName = compositionLocalOf<UTooltipName?> { null }
