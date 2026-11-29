package dev.knshell.atlas.runner

import dev.knshell.atlas.runner.golden.GoldenConfig
import dev.knshell.atlas.runner.golden.GoldenController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DeclaredFontsTest {

    @Test
    fun `the window takes its fonts file from what the build wrote`() {
        val written = "#Sun Nov 29\ndigest=ab12\npreview=/home/a\\ b/c\\:d\\=e/\\u0444/preview.conf\n"

        assertEquals("/home/a b/c:d=e/ф/preview.conf", previewFontsConfig(written))
        assertNull(previewFontsConfig("#Sun Nov 29\ndigest=system\n"))
        assertNull(previewFontsConfig("preview=\n"))
    }

    @Test
    fun `with fonts missing nothing is checked and the reason is given`() {
        val config = GoldenConfig.parse(
            "compositor=/c\ngoldens=/g\noutput=/o\nfontsProblem=fonts are missing: x: offline\n",
        )!!
        val golden = GoldenController(config = { config }, binaryStamp = "b", ownBinary = "/atlas")

        golden.check()

        assertFalse(golden.running)
        assertEquals("перевірка неможлива: fonts are missing: x: offline", golden.problem)
    }
}
