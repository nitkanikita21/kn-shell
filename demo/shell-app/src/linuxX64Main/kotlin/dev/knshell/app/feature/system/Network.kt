package dev.knshell.app.feature.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.app.core.format.ByteUnit
import dev.knshell.app.core.format.fillPlaceholders
import dev.knshell.app.core.format.requireKnownPlaceholders
import dev.knshell.app.core.format.toUnit
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.app.ui.Indicator
import dev.knshell.app.ui.IndicatorColor
import dev.knshell.app.ui.IndicatorLook
import dev.knshell.app.ui.IndicatorStyle
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.onClick
import dev.knshell.compose.pointerCursor
import dev.knshell.compose.semantics
import dev.knshell.core.NetworkState
import dev.knshell.icons.lucide.Lucide
import dev.knshell.services.NetworkService
import dev.knshell.services.ShellService
import dev.knshell.ui.format
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/**
 * Params of the `network` widget. [format] is the text of the folded badge, with the placeholders of
 * [NETWORK_PLACEHOLDERS]; a click unfolds it into two badges, download and upload, and folds it back.
 * Without a connection the badge is a warning: a crossed-out globe and no text. [icon] shows the icons
 * of the traffic.
 */
@Serializable
data class NetworkParams(
    val format: String = "{total}",
    override val style: IndicatorStyle = IndicatorStyle.Badge,
    override val color: IndicatorColor = IndicatorColor.Primary,
    override val icon: Boolean = true,
    override val border: Boolean = false,
) : IndicatorLook {
    init {
        requireKnownPlaceholders(format, NETWORK_PLACEHOLDERS)
    }
}

class NetworkWidget(private val service: NetworkService) : WidgetFactory<NetworkParams> {
    override val id: String = "network"
    override val params: KSerializer<NetworkParams> = NetworkParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: NetworkParams) {
        val network by service.state.collectAsState()
        NetworkIndicator(network, params)
    }
}

@Composable
fun NetworkIndicator(network: NetworkState, params: NetworkParams) {
    var unfolded by remember { mutableStateOf(false) }
    UTooltip(text = networkTooltip(network), side = USide.Bottom) { trigger ->
        Row(
            spacing = 4,
            modifier = trigger.modifier
                .onClick {
                    unfolded = !unfolded
                    trigger.onClick()
                }
                .pointerCursor()
                .semantics(Semantics(role = Role.Button, expanded = unfolded.takeIf { network.online })),
        ) {
            when {
                !network.online -> Indicator("", params, Lucide.GlobeOff, "No connection", color = UColor.Warning)
                unfolded -> {
                    val down = rate(network.rxBytesPerSec)
                    val up = rate(network.txBytesPerSec)
                    Indicator(down, params, Lucide.ArrowDown, "Download: $down")
                    Indicator(up, params, Lucide.ArrowUp, "Upload: $up")
                }
                else -> formatNetwork(params.format, network).let { Indicator(it, params, Lucide.ArrowDownUp, "Network: $it") }
            }
        }
    }
}

/** The placeholders of [NetworkParams.format]. */
val NETWORK_PLACEHOLDERS = listOf("total", "down", "up", "ssid", "signal", "ip", "iface", "type")

/** [format] with the readings of [network]: rates per second, signal in %. */
fun formatNetwork(format: String, network: NetworkState): String = fillPlaceholders(format) { name ->
    when (name) {
        "total" -> rate(network.rxBytesPerSec + network.txBytesPerSec)
        "down" -> rate(network.rxBytesPerSec)
        "up" -> rate(network.txBytesPerSec)
        "ssid" -> network.ssid.ifEmpty { null }
        "signal" -> network.signalStrength.takeIf { network.connectionType == "wifi" }?.let { "$it%" }
        "ip" -> network.ipAddress.ifEmpty { null }
        "iface" -> network.`interface`.ifEmpty { null }
        "type" -> network.connectionType
        else -> null
    }
}

/** The connection, its address and how much went through it since boot. */
fun networkTooltip(network: NetworkState): String {
    if (!network.online) return "Not connected"
    val wifi = network.connectionType == "wifi"
    return listOfNotNull(
        if (wifi) "Wi-Fi ${network.ssid} (${network.signalStrength}%)" else "Ethernet",
        listOf(network.`interface`, network.ipAddress).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { null },
        "↓ ${size(network.totalRxBytes)} ↑ ${size(network.totalTxBytes)} since boot",
    ).joinToString("\n")
}

private val NetworkState.online: Boolean get() = connectionType != "disconnected"

/** A rate in decimal units, the way network speeds are given: `0 B/s`, `840 KB/s`, `1.2 MB/s`. */
fun rate(bytesPerSec: ULong): String = "${size(bytesPerSec)}/s"

private fun size(bytes: ULong): String {
    val unit = listOf(ByteUnit.GB, ByteUnit.MB, ByteUnit.KB).firstOrNull { bytes >= it.bytes } ?: return "$bytes B"
    val value = bytes.toUnit(unit)
    return "${value.format(if (value < 10f) 1 else 0)} ${unit.name}"
}
