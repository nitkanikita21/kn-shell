package dev.knshell.atlas.gradle

import org.gradle.api.GradleException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GoldenWorkersTest {

    @Test
    fun `four workers by default and fewer on a small machine`() {
        assertEquals(4, goldenWorkers(null, null, null, processors = 32))
        assertEquals(4, goldenWorkers(null, null, null, processors = 8))
        assertEquals(2, goldenWorkers(null, null, null, processors = 4))
        assertEquals(1, goldenWorkers(null, null, null, processors = 1))
    }

    @Test
    fun `the machine has the last word over the module`() {
        assertEquals(2, goldenWorkers(null, null, declared = 2, processors = 32))
        assertEquals(12, goldenWorkers(null, local = " 12 ", declared = 2, processors = 32))
        assertEquals(1, goldenWorkers(property = "1", local = "12", declared = 2, processors = 32))
    }

    @Test
    fun `a number asked for is taken as it is`() {
        assertEquals(16, goldenWorkers(null, "16", null, processors = 2))
    }

    @Test
    fun `anything but a positive number says where it stands`() {
        for (wrong in listOf("0", "-1", "many", "")) {
            val failure = assertFailsWith<GradleException> { goldenWorkers(null, wrong, null, processors = 8) }

            assertTrue("local.properties" in failure.message!!, failure.message)
        }
        assertFailsWith<GradleException> { goldenWorkers(null, null, declared = 0, processors = 8) }
    }
}
