package dev.knshell.app.feature.bar

import androidx.compose.runtime.Composable
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.config.BarConfig
import dev.knshell.app.core.config.BarPosition
import dev.knshell.app.core.config.ShellConfig
import dev.knshell.app.core.config.StaticConfigService
import dev.knshell.app.core.services.ServiceUsage
import dev.knshell.app.core.surfaces.OutputTarget
import dev.knshell.app.core.surfaces.OpenSurface
import dev.knshell.app.core.surfaces.SurfaceHost
import dev.knshell.app.core.surfaces.SurfaceManager
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.shell.BarAnchor
import dev.knshell.shell.BarWindowSpec
import dev.knshell.shell.Monitor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Keeps the names of the windows that are open: a window is named by its edge, "top" or "bottom", and its monitor, "top@DP-1". */
private class FakeHost : SurfaceHost {
    val open = mutableSetOf<String>()

    override fun open(spec: BarWindowSpec, content: @Composable () -> Unit): OpenSurface {
        val edge = if (BarAnchor.Top in spec.anchors) "top" else "bottom"
        val name = edge + (spec.output?.let { "@$it" } ?: "")
        open += name
        return OpenSurface { open -= name }
    }
}

class BarSurfacesTest {

    private val config = StaticConfigService(
        ShellConfig(
            bars = listOf(
                BarConfig(id = "main", position = BarPosition.Top),
                BarConfig(id = "side", position = BarPosition.Bottom),
            ),
        ),
    )

    /** Waits until the open windows are exactly [expected], for up to 2 s. Everything runs on one thread. */
    private suspend fun awaitOpen(host: FakeHost, expected: Set<String>) {
        withTimeout(2_000) {
            while (host.open != expected) delay(10)
        }
    }

    @Test
    fun hideClosesABarShowReopensIt() = runBlocking {
        val host = FakeHost()
        val bars = BarSurfaces(config, WidgetRegistry(emptyList(), Json), CommandBus(emptyList()))
        val job = bars.attach(SurfaceManager(host), MutableStateFlow(emptyList()), ServiceUsage.on(this), this)
        try {
            awaitOpen(host, setOf("top", "bottom"))

            assertIs<CommandResult.Ok>(bars.hide("main"))
            awaitOpen(host, setOf("bottom"))

            assertIs<CommandResult.Ok>(bars.show("main"))
            awaitOpen(host, setOf("top", "bottom"))
        } finally {
            job.cancel()
        }
    }

    @Test
    fun toggleWithoutIdHidesAllThenShowsAll() = runBlocking {
        val host = FakeHost()
        val bars = BarSurfaces(config, WidgetRegistry(emptyList(), Json), CommandBus(emptyList()))
        val job = bars.attach(SurfaceManager(host), MutableStateFlow(emptyList()), ServiceUsage.on(this), this)
        try {
            awaitOpen(host, setOf("top", "bottom"))

            bars.toggle(null)
            awaitOpen(host, emptySet())

            bars.toggle(null)
            awaitOpen(host, setOf("top", "bottom"))
        } finally {
            job.cancel()
        }
    }

    @Test
    fun unknownBarIsAnErrorListingTheBars() = runBlocking {
        val host = FakeHost()
        val bars = BarSurfaces(config, WidgetRegistry(emptyList(), Json), CommandBus(emptyList()))
        val job = bars.attach(SurfaceManager(host), MutableStateFlow(emptyList()), ServiceUsage.on(this), this)
        try {
            awaitOpen(host, setOf("top", "bottom"))

            assertEquals(
                CommandResult.Error("Unknown bar \"nope\". Bars of the config: main, side"),
                bars.hide("nope"),
            )
            awaitOpen(host, setOf("top", "bottom"))
        } finally {
            job.cancel()
        }
    }

    private fun monitor(connector: String) = Monitor(connector, null, 0, 0, 1920, 1080, 1)

    @Test
    fun barsFollowTheMonitorsTheyAskFor() = runBlocking {
        val host = FakeHost()
        val config = StaticConfigService(
            ShellConfig(
                bars = listOf(
                    BarConfig(id = "everywhere", position = BarPosition.Top, output = OutputTarget.All),
                    BarConfig(id = "tv", position = BarPosition.Bottom, output = OutputTarget.Named("HDMI-A-1")),
                ),
            ),
        )
        val monitors = MutableStateFlow(listOf(monitor("DP-1")))
        val bars = BarSurfaces(config, WidgetRegistry(emptyList(), Json), CommandBus(emptyList()))
        val job = bars.attach(SurfaceManager(host), monitors, ServiceUsage.on(this), this)
        try {
            awaitOpen(host, setOf("top@DP-1"))

            monitors.value = listOf(monitor("DP-1"), monitor("HDMI-A-1"))
            awaitOpen(host, setOf("top@DP-1", "top@HDMI-A-1", "bottom@HDMI-A-1"))

            monitors.value = listOf(monitor("HDMI-A-1"))
            awaitOpen(host, setOf("top@HDMI-A-1", "bottom@HDMI-A-1"))

            monitors.value = emptyList()
            awaitOpen(host, emptySet())
        } finally {
            job.cancel()
        }
    }
}
