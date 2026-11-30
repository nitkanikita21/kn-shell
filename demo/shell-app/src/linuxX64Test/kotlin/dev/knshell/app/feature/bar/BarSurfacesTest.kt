package dev.knshell.app.feature.bar

import androidx.compose.runtime.Composable
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.config.BarConfig
import dev.knshell.app.core.config.BarPosition
import dev.knshell.app.core.config.ShellConfig
import dev.knshell.app.core.config.StaticConfigService
import dev.knshell.app.core.surfaces.OpenSurface
import dev.knshell.app.core.surfaces.SurfaceHost
import dev.knshell.app.core.surfaces.SurfaceManager
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.shell.BarAnchor
import dev.knshell.shell.BarWindowSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Keeps the names of the windows that are open: a window is named by its edge, "top" or "bottom". */
private class FakeHost : SurfaceHost {
    val open = mutableSetOf<String>()

    override fun open(spec: BarWindowSpec, content: @Composable () -> Unit): OpenSurface {
        val name = if (BarAnchor.Top in spec.anchors) "top" else "bottom"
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
        val job = bars.attach(SurfaceManager(host), this)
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
        val job = bars.attach(SurfaceManager(host), this)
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
        val job = bars.attach(SurfaceManager(host), this)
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
}
