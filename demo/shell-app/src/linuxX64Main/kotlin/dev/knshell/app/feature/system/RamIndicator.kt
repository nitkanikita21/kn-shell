package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import dev.knshell.app.core.format.ByteUnit
import dev.knshell.app.core.format.toUnit
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.MemoryService
import dev.knshell.ui.format
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant

@Serializable
enum class DisplayType {
    @SerialName("size") Size,
    @SerialName("percent") Percent,
}

@Composable
fun RamIndicator(
    service: MemoryService,
    displayType: DisplayType = DisplayType.Size
) {
    val memory by service.state.collectAsState()
    if(memory == null) return

    val label = when(displayType) {
        DisplayType.Percent -> "${(memory!!.totalBytes!! / memory!!.usedBytes!!)} %"
        DisplayType.Size -> memory!!.usedBytes!!.toUnit(ByteUnit.GiB).format(1) + "GiB"
    }

    UBadge(
        label,
        leadingIcon = Lucide.MemoryStick,
        color = UColor.Primary,
        variant = UVariant.Subtle,
    )
}
