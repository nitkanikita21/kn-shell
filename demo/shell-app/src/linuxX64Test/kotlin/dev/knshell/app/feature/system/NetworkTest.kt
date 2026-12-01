package dev.knshell.app.feature.system

import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.widgets.ResolvedWidget
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.core.NetworkState
import dev.knshell.services.NetworkService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private fun state(type: String = "wifi", rx: ULong = 1_200_000uL, tx: ULong = 840uL) = NetworkState(
    rxBytesPerSec = rx,
    txBytesPerSec = tx,
    totalRxBytes = 3_400_000_000uL,
    totalTxBytes = 120_000_000uL,
    `interface` = "wlo1",
    connectionType = type,
    ssid = if (type == "wifi") "home" else "",
    signalStrength = if (type == "wifi") 62 else 0,
    ipAddress = "192.168.1.5",
)

class NetworkTest {
    @Test
    fun ratesAreGivenInDecimalUnits() {
        assertEquals(listOf("0 B/s", "840 B/s", "1.2 MB/s", "840 KB/s"), listOf(0uL, 840uL, 1_200_000uL, 840_000uL).map(::rate))
    }

    @Test
    fun theFormatFillsInTheReadings() {
        assertEquals("1.2 MB/s", formatNetwork(NetworkParams().format, state()))
        assertEquals("↓1.2 MB/s ↑840 B/s", formatNetwork("↓{down} ↑{up}", state()))
        assertEquals("home 62% wlo1", formatNetwork("{ssid} {signal} {iface}", state()))
        assertEquals("– –", formatNetwork("{ssid} {signal}", state(type = "ethernet")))
    }

    @Test
    fun theTooltipDescribesTheConnection() {
        assertEquals(
            "Wi-Fi home (62%)\nwlo1 · 192.168.1.5\n↓ 3.4 GB ↑ 120 MB since boot",
            networkTooltip(state()),
        )
        assertEquals("Not connected", networkTooltip(state(type = "disconnected")))
    }

    @Test
    fun anUnknownPlaceholderIsABadParam() {
        val resolved = WidgetRegistry(listOf(NetworkWidget(NetworkService())), Json)
            .resolve(WidgetEntry("network", JsonObject(mapOf("format" to JsonPrimitive("{speed}")))))
        assertIs<ResolvedWidget.Error>(resolved)
    }
}
