package dev.knshell.atlas.core.arg

import dev.knshell.compose.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArgTextTest {

    @Test
    fun `a colour is written as six hex digits and read in either case`() {
        assertEquals("#0A0BFF", hexOf(Color(10, 11, 255)))
        assertEquals(Color(46, 194, 126), colorOf("#2ec27E"))
        assertEquals(Color(46, 194, 126), colorOf(" 2EC27E "))
        listOf("", "#", "#2EC27", "#2EC27E0", "#2EC27G", "red", "-2EC27").forEach { assertNull(colorOf(it), it) }
    }

    @Test
    fun `a value comes back from its text only when the arg can take it`() {
        val flag = Arg.Flag("flag", false)
        val size = Arg.Choice("size", listOf("S", "M"), "S")
        val count = Arg.IntNum("count", 1, 0..5)
        val share = Arg.FloatNum("share", 0.5f, 0f..1f)
        val paint = Arg.Paint("paint", Color(1, 2, 3))

        assertEquals(true, flag.parse(flag.format(true)))
        assertEquals("M", size.parse("m"))
        assertNull(size.parse("L"))
        assertEquals(5, count.parse("5"))
        assertNull(count.parse("6"))
        assertEquals(0.25f, share.parse(share.format(0.25f)))
        assertNull(share.parse("2"))
        assertEquals(Color(1, 2, 3), paint.parse(paint.format(paint.default)))
    }
}
