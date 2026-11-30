package dev.knshell.app.core.surfaces

import androidx.compose.runtime.Composable
import dev.knshell.shell.BarWindowSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Records every open and close as a line such as `open 0 bar/top`; the id counts the opens. */
private class FakeHost : SurfaceHost {
    val log = mutableListOf<String>()
    private var nextId = 0

    override fun open(spec: BarWindowSpec, content: @Composable () -> Unit): OpenSurface {
        val id = nextId++
        log += "open $id ${spec.title}"
        return OpenSurface { log += "close $id ${spec.title}" }
    }
}

class SurfaceManagerTest {

    private val host = FakeHost()
    private val manager = SurfaceManager(host)

    private fun request(owner: String, id: String, height: Int = 40, output: String? = null) = SurfaceRequest(
        key = SurfaceKey(owner, id, output),
        window = BarWindowSpec(title = "$owner/$id", height = height),
        content = {},
    )

    @Test
    fun firstReconcileOpensAll() {
        manager.reconcile("bar", listOf(request("bar", "top"), request("bar", "bottom")))

        assertEquals(listOf("open 0 bar/top", "open 1 bar/bottom"), host.log)
    }

    @Test
    fun sameRequestsAgainChangeNothing() {
        val requests = listOf(request("bar", "top"), request("bar", "bottom"))
        manager.reconcile("bar", requests)
        manager.reconcile("bar", requests)
        manager.reconcile("bar", listOf(request("bar", "top"), request("bar", "bottom")))

        assertEquals(listOf("open 0 bar/top", "open 1 bar/bottom"), host.log)
    }

    @Test
    fun removedKeyCloses() {
        manager.reconcile("bar", listOf(request("bar", "top"), request("bar", "bottom")))
        manager.reconcile("bar", listOf(request("bar", "top")))

        assertEquals(listOf("open 0 bar/top", "open 1 bar/bottom", "close 1 bar/bottom"), host.log)
    }

    @Test
    fun changedSpecClosesBeforeReopening() {
        manager.reconcile("bar", listOf(request("bar", "top", height = 40)))
        manager.reconcile("bar", listOf(request("bar", "top", height = 60)))

        assertEquals(listOf("open 0 bar/top", "close 0 bar/top", "open 1 bar/top"), host.log)
    }

    @Test
    fun otherOwnersAreNotTouched() {
        manager.reconcile("panel", listOf(request("panel", "launcher")))
        manager.reconcile("bar", listOf(request("bar", "top")))
        manager.reconcile("bar", emptyList())

        assertEquals(listOf("open 0 panel/launcher", "open 1 bar/top", "close 1 bar/top"), host.log)

        manager.reconcile("panel", emptyList())
        assertEquals(
            listOf("open 0 panel/launcher", "open 1 bar/top", "close 1 bar/top", "close 0 panel/launcher"),
            host.log,
        )
    }

    @Test
    fun outputIsPartOfTheKey() {
        manager.reconcile("bar", listOf(request("bar", "top"), request("bar", "top", output = "DP-1")))

        assertEquals(listOf("open 0 bar/top", "open 1 bar/top"), host.log)
    }

    @Test
    fun duplicateKeysThrow() {
        assertFailsWith<IllegalArgumentException> {
            manager.reconcile("bar", listOf(request("bar", "top"), request("bar", "top")))
        }
        assertEquals(emptyList(), host.log)
    }

    @Test
    fun requestForAnotherOwnerThrows() {
        assertFailsWith<IllegalArgumentException> {
            manager.reconcile("bar", listOf(request("panel", "launcher")))
        }
        assertEquals(emptyList(), host.log)
    }
}
