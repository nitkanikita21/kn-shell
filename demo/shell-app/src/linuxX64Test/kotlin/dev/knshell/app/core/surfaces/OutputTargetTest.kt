package dev.knshell.app.core.surfaces

import kotlin.test.Test
import kotlin.test.assertEquals

class OutputTargetTest {
    private val plugged = listOf("DP-1", "HDMI-A-1")

    @Test
    fun theDefaultIsOneSurfaceWhereverTheCompositorPutsIt() {
        assertEquals(listOf(null), OutputTarget.Default.resolve(plugged))
        assertEquals(listOf(null), OutputTarget.Default.resolve(emptyList()))
    }

    @Test
    fun allIsEveryMonitorThereIs() {
        assertEquals(plugged, OutputTarget.All.resolve(plugged))
        assertEquals(emptyList(), OutputTarget.All.resolve(emptyList()))
    }

    @Test
    fun aNamedMonitorCountsOnlyWhileItIsPluggedIn() {
        assertEquals(listOf("DP-1"), OutputTarget.Named("DP-1").resolve(plugged))
        assertEquals(emptyList(), OutputTarget.Named("DP-2").resolve(plugged))
    }

    @Test
    fun parsesAStarAsEveryMonitor() {
        assertEquals(OutputTarget.All, OutputTarget.parse("*"))
        assertEquals(OutputTarget.Named("eDP-1"), OutputTarget.parse("eDP-1"))
    }
}
