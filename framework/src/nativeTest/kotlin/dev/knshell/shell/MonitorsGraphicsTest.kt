@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.shell

import kn.gtk.gtk_init_check
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonitorsGraphicsTest {

    @Test
    fun listsTheOutputOfTheCompositorByItsConnector() {
        check(gtk_init_check() != 0) { "needs a display connection" }
        val watch = ShellRuntime.instance().monitorWatch
        val monitors = watch.monitors.value
        // headless-compositor has one output, named HEADLESS-1.
        assertEquals(listOf("HEADLESS-1"), monitors.map { it.connector })
        assertTrue(monitors.single().width > 0 && monitors.single().height > 0)
        assertNotNull(watch.find("HEADLESS-1"))
        assertNull(watch.find("DP-9"))
    }
}
