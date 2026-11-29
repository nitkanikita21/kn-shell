package dev.knshell.atlas.gradle

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Downloads are served from `file:` addresses, so nothing here needs a network. */
class FontStoreTest {

    private val root: File = createTempDirectory("atlas-fonts").toFile()
    private val warnings = mutableListOf<String>()

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    private fun file(path: String, content: String = path): File = root.resolve(path).apply {
        parentFile.mkdirs()
        writeText(content)
    }

    private fun store(offline: Boolean = false) =
        FontStore(root.resolve("cache"), root.resolve("work"), offline) { warnings += it }

    private fun address(file: File) = file.toURI().toString()

    private fun names(set: FontSet) = set.files.map { it.name }

    private fun zip(name: String, vararg entries: String): File = root.resolve(name).also { archive ->
        ZipOutputStream(archive.outputStream()).use { out ->
            entries.forEach { entry ->
                out.putNextEntry(ZipEntry(entry))
                out.write(entry.toByteArray())
                out.closeEntry()
            }
        }
    }

    @Test
    fun `the digest is of the files and their names wherever they lie`() {
        file("one/b.ttf", "B")
        file("one/a.otf", "A")
        file("one/LICENSE.txt")
        file("two/a.otf", "A")
        file("three/deeper/b.ttf", "B")
        val together = store().collect(listOf(root.resolve("one")), emptyList())
        val apart = store().collect(listOf(root.resolve("two"), root.resolve("three")), emptyList())

        assertEquals(listOf("a.otf", "b.ttf"), names(together))
        assertEquals(together.digest(), apart.digest())
        file("two/a.otf", "other")
        assertNotEquals(together.digest(), apart.let { FontSet(it.directories, emptyList()).digest() })
    }

    @Test
    fun `a declared directory without fonts is a mistake`() {
        file("empty/readme.txt")

        assertFailsWith<IllegalArgumentException> { store().collect(listOf(root.resolve("empty")), emptyList()) }
        assertFailsWith<IllegalArgumentException> { store().collect(listOf(root.resolve("none")), emptyList()) }
    }

    @Test
    fun `a download is kept and not asked for again`() {
        val served = file("served/Sans.ttf", "glyphs")
        val spec = DownloadSpec(address(served), sha256(served), emptyList())

        assertEquals(listOf("Sans.ttf"), names(store().collect(emptyList(), listOf(spec))))
        served.delete()
        val again = store(offline = true).collect(emptyList(), listOf(spec))

        assertEquals(emptyList(), again.problems)
        assertEquals("glyphs", again.files.single().readText())
        assertEquals(emptyList(), warnings)
    }

    @Test
    fun `without a sum the build says what it is`() {
        val served = file("served/Sans.ttf", "glyphs")

        store().collect(emptyList(), listOf(DownloadSpec(address(served), null, emptyList())))

        assertContains(warnings.single(), "sha256 = \"${sha256(served)}\"")
    }

    @Test
    fun `a file that is not the declared one is refused and not kept`() {
        val served = file("served/Sans.ttf", "glyphs")
        val wrong = DownloadSpec(address(served), "0".repeat(64), emptyList())

        val set = store().collect(emptyList(), listOf(wrong))

        assertContains(set.problems.single(), "not the declared")
        assertEquals(emptyList(), set.files)
        assertFalse(root.resolve("cache").walkTopDown().any { it.isFile })
    }

    @Test
    fun `what cannot be had is reported and the rest is there`() {
        val local = file("own/Mono.ttf")
        val offline = store(offline = true)
            .collect(listOf(local.parentFile), listOf(DownloadSpec("https://example.invalid/Sans.ttf", null, emptyList())))
        val gone = store().collect(emptyList(), listOf(DownloadSpec(address(root.resolve("no/Sans.ttf")), null, emptyList())))

        assertContains(offline.problems.single(), "offline")
        assertEquals(listOf("Mono.ttf"), names(offline))
        assertEquals(1, gone.problems.size)
    }

    @Test
    fun `an archive gives the fonts that were asked for and nothing outside its place`() {
        val archive = zip("Sans.zip", "ttf/Sans-Regular.ttf", "ttf/Sans-Thin.ttf", "README.md", "../../Escape-Regular.ttf")
        val spec = DownloadSpec(address(archive), null, listOf("*-Regular.ttf"))

        val set = store().collect(emptyList(), listOf(spec))

        assertEquals(listOf("Escape-Regular.ttf", "Sans-Regular.ttf"), names(set))
        assertTrue(set.files.all { it.parentFile == root.resolve("work/downloads/0") }, "${set.files}")
        val none = store().collect(emptyList(), listOf(DownloadSpec(address(archive), null, listOf("*.otf"))))
        assertContains(none.problems.single(), "matches *.otf")
    }

    @Test
    fun `a tar archive is unpacked too`() {
        file("tree/Sans-Regular.ttf", "r")
        file("tree/Sans-Bold.ttf", "b")
        val archive = root.resolve("Sans.tar.gz")
        val status = ProcessBuilder("tar", "-czf", archive.path, "-C", root.resolve("tree").path, ".").start().waitFor()
        assertEquals(0, status)

        val set = store().collect(emptyList(), listOf(DownloadSpec(address(archive), null, listOf("*-Bold.ttf"))))

        assertEquals(listOf("Sans-Bold.ttf"), names(set))
    }

    @Test
    fun `the window hides the system copies of declared families and a golden run has no system fonts`() {
        val directory = root.resolve("a & b")

        val preview = previewFontsConfig(listOf(directory), "/etc/fonts/fonts.conf", listOf("/usr/share/fonts/Sans.ttf"))
        val golden = goldenFontsConfig(listOf(directory))

        assertTrue(preview.indexOf("a &amp; b</dir>") < preview.indexOf("<include"), preview)
        assertContains(preview, "<rejectfont>")
        assertContains(preview, "<glob>/usr/share/fonts/Sans.ttf</glob>")
        assertFalse("<include" in golden)
    }

    @Test
    fun `a declaration survives being an input of the build`() {
        val download = FontDownload("https://example.org/a.zip").apply {
            sha256 = "AB"
            include("*.ttf", "b?.otf")
        }

        val decoded = DownloadSpec.decode(download.encoded())

        assertEquals(Triple(download.url, "ab", listOf("*.ttf", "b?.otf")), Triple(decoded.url, decoded.sha256, decoded.includes))
    }
}
