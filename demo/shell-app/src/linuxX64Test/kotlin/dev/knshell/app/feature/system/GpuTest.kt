package dev.knshell.app.feature.system

import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.widgets.ResolvedWidget
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.core.GpuPowerState
import dev.knshell.core.GpuStats
import dev.knshell.core.GpuVendor
import dev.knshell.services.GpuService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun card(id: String, vendor: GpuVendor, vram: ULong?, state: GpuPowerState = GpuPowerState.ACTIVE, load: Float? = 10f) =
    GpuStats(id, vendor, "$vendor card", state, load, vram?.let { it / 2uL }, vram, 50f, 1200u, 30f, null, null)

class GpuTest {
    private val intel = card("0000:00:02.0", GpuVendor.INTEL, null)
    private val apu = card("0000:74:00.0", GpuVendor.AMD, 512uL shl 20)
    private val nvidia = card("0000:01:00.0", GpuVendor.NVIDIA, 6uL shl 30, GpuPowerState.SUSPENDED, null)

    private fun resolve(vararg params: Pair<String, String>): ResolvedWidget =
        WidgetRegistry(listOf(GpuWidget(GpuService())), Json).resolve(
            WidgetEntry("gpu", JsonObject(params.associate { it.first to JsonPrimitive(it.second) })),
        )

    @Test
    fun withoutCardsEveryCardIsShownTheBiggestFirst() {
        assertEquals(listOf(nvidia, apu, intel), GpuParams().select(listOf(intel, apu, nvidia)))
    }

    @Test
    fun cardsAreShownInTheOrderTheConfigGives() {
        val all = listOf(intel, apu, nvidia)
        assertEquals(listOf(apu), GpuParams(card = "0000:74:00.0").select(all))
        assertEquals(listOf(intel, nvidia), GpuParams(cards = "0000:00:02.0  0000:01:00.0").select(all))
        assertEquals(emptyList(), GpuParams(card = "0000:99:00.0").select(all))
    }

    @Test
    fun theFormatFillsInTheReadingsAndADashForWhatIsMissing() {
        assertEquals("d 10% 50°", formatGpu("d {usage}% {temp}°", apu))
        assertEquals("0.3/0.5 GiB 1200 MHz 30 W", formatGpu("{vram}/{vram-total} GiB {freq} MHz {power} W", apu))
        assertEquals("– AMD card", formatGpu("{usage} {name}", card("x", GpuVendor.AMD, null, load = null)))
    }

    @Test
    fun badParamsAreRejectedWithTheReason() {
        val both = resolve("card" to "a", "cards" to "b")
        assertIs<ResolvedWidget.Error>(both)
        assertTrue("card or cards" in both.message, both.message)
        val unknown = resolve("format" to "{load}%")
        assertIs<ResolvedWidget.Error>(unknown)
        assertTrue("{load}" in unknown.message, unknown.message)
        assertIs<ResolvedWidget.Ok<*>>(resolve("cards" to "a b", "format" to "{usage}%"))
    }

    @Test
    fun theTooltipGivesTheAddressesForTheConfig() {
        assertEquals(
            "NVIDIA card (0000:01:00.0): asleep\n \nAMD card (0000:74:00.0): 10% · 0.3 / 0.5 GiB · 50°C",
            gpuTooltip(listOf(nvidia, apu)),
        )
    }
}
