// ---------------------------------------------------------------------------
// The declared fonts made into files: downloaded once and kept, unpacked, and described to
// fontconfig. Plain files and processes, no Gradle.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.gradle

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile

internal val FONT_EXTENSIONS = setOf("ttf", "otf", "ttc")
private val TAR_NAME = Regex(""".*\.(tar|tgz|txz|tbz2|tar\.(gz|xz|bz2|zst))$""", RegexOption.IGNORE_CASE)
private const val CONNECT_MS = 15_000
private const val READ_MS = 60_000

/** One download as the task keeps it, see [FontDownload.encoded]. */
internal class DownloadSpec(val url: String, val sha256: String?, val includes: List<String>) {
    companion object {
        fun decode(text: String): DownloadSpec {
            val parts = text.split('\t')
            return DownloadSpec(parts[0], parts[1].trim().lowercase().ifEmpty { null }, parts.drop(2))
        }
    }
}

/** The fonts a build has: the [directories] that hold them and why some are missing, if some are. */
internal class FontSet(val directories: List<File>, val problems: List<String>) {
    /** Every font file, in the order that makes the digest. */
    val files: List<File> = directories.flatMap(::fontsIn).sortedWith(compareBy({ it.name }, { sha256(it) }))

    /** Which fonts these are, whatever directories they came from. */
    fun digest(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        files.forEach { file ->
            digest.update(file.name.toByteArray())
            digest.update(file.readBytes())
        }
        return hex(digest.digest()).take(16)
    }
}

internal fun fontsIn(directory: File): List<File> = directory.walkTopDown()
    .filter { it.isFile && it.extension.lowercase() in FONT_EXTENSIONS }
    .toList()

private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

internal fun sha256(file: File): String = hex(MessageDigest.getInstance("SHA-256").digest(file.readBytes()))

private fun sha256(text: String): String = hex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray()))

internal class FontStore(
    /** Where downloads are kept between builds, `clean` included. */
    private val cache: File,
    /** Where this build unpacks them. */
    private val work: File,
    private val offline: Boolean,
    private val warn: (String) -> Unit,
) {
    /**
     * [declared] directories and what the [downloads] gave. A download that cannot be had is a
     * problem to report, not a failure: the atlas can still be run with the system fonts.
     */
    fun collect(declared: List<File>, downloads: List<DownloadSpec>): FontSet {
        declared.forEach { directory ->
            require(directory.isDirectory) { "atlas fonts: $directory is not a directory" }
            require(fontsIn(directory).isNotEmpty()) {
                "atlas fonts: no font files (${FONT_EXTENSIONS.joinToString()}) in $directory"
            }
        }
        val unpacked = work.resolve("downloads")
        unpacked.deleteRecursively()
        val problems = mutableListOf<String>()
        val fetched = downloads.mapIndexedNotNull { index, spec ->
            try {
                unpack(spec, fetch(spec), unpacked.resolve(index.toString()))
            } catch (e: IOException) {
                problems += "${spec.url}: ${e.message ?: e::class.simpleName}"
                null
            }
        }
        return FontSet(declared + fetched, problems)
    }

    /** The file of [spec], from the cache or the network. Throws [IOException] when neither has it. */
    private fun fetch(spec: DownloadSpec): File {
        val name = spec.url.substringBefore('?').substringAfterLast('/').ifEmpty { "font" }
        val kept = cache.resolve(sha256(spec.url).take(16)).resolve(name)
        if (!kept.isFile || (spec.sha256 != null && sha256(kept) != spec.sha256)) {
            if (offline) throw IOException("Gradle is offline and the file is not in the cache")
            kept.parentFile.mkdirs()
            // Beside its place, so that a download that is cut short is never taken for the file.
            val part = File(kept.path + ".part")
            try {
                download(spec.url, part)
                val got = sha256(part)
                if (spec.sha256 != null && got != spec.sha256) {
                    throw IOException("its sha256 is $got, not the declared ${spec.sha256}")
                }
                kept.delete()
                if (!part.renameTo(kept)) throw IOException("cannot write $kept")
            } finally {
                part.delete()
            }
        }
        if (spec.sha256 == null) {
            warn("atlas fonts: no sha256 for ${spec.url}; add sha256 = \"${sha256(kept)}\"")
        }
        return kept
    }

    private fun download(url: String, into: File) {
        val connection = URI(url).toURL().openConnection()
        connection.connectTimeout = CONNECT_MS
        connection.readTimeout = READ_MS
        if (connection is HttpURLConnection && connection.responseCode !in 200..299) {
            throw IOException("the server answered ${connection.responseCode}")
        }
        connection.getInputStream().use { input -> into.outputStream().use { input.copyTo(it) } }
    }

    /** The fonts of [file] in [into], flat: the file itself, or those of the archive it is. */
    private fun unpack(spec: DownloadSpec, file: File, into: File): File {
        into.mkdirs()
        val wanted = spec.includes.map(::glob)
        fun taken(name: String) = name.substringAfterLast('.').lowercase() in FONT_EXTENSIONS &&
            (wanted.isEmpty() || wanted.any { it.matches(name) })
        when {
            file.extension.lowercase() in FONT_EXTENSIONS -> file.copyTo(into.resolve(file.name), overwrite = true)

            // Only the file name of an entry is used, so no entry can be written outside.
            file.extension.equals("zip", ignoreCase = true) -> ZipFile(file).use { zip ->
                zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
                    val name = entry.name.substringAfterLast('/')
                    if (taken(name)) {
                        zip.getInputStream(entry).use { input -> into.resolve(name).outputStream().use { input.copyTo(it) } }
                    }
                }
            }

            TAR_NAME.matches(file.name) -> {
                val all = work.resolve("tar").also { it.deleteRecursively() }.also { it.mkdirs() }
                // GNU tar keeps what it unpacks inside the directory it is given.
                val (status, output) = run(listOf("tar", "-xf", file.absolutePath, "-C", all.absolutePath))
                if (status != 0) throw IOException("tar failed: ${output.trim()}")
                // Regular files only: a link in an archive could point anywhere.
                fontsIn(all).filter { taken(it.name) && java.nio.file.Files.isRegularFile(it.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS) }
                    .forEach { it.copyTo(into.resolve(it.name), overwrite = true) }
                all.deleteRecursively()
            }

            else -> throw IOException("neither a font file nor a zip or tar archive")
        }
        if (fontsIn(into).isEmpty()) {
            throw IOException("no font in it" + if (wanted.isEmpty()) "" else " matches ${spec.includes.joinToString()}")
        }
        return into
    }

    private fun glob(pattern: String): Regex = Regex(
        pattern.map {
            when (it) {
                '*' -> ".*"
                '?' -> "."
                else -> Regex.escape(it.toString())
            }
        }.joinToString(""),
    )
}

/** The exit status of [command] and what it printed; -1 when it cannot be started. */
private fun run(command: List<String>, environment: Map<String, String> = emptyMap()): Pair<Int, String> = try {
    val builder = ProcessBuilder(command).redirectErrorStream(true)
    builder.environment().putAll(environment)
    val process = builder.start()
    val output = process.inputStream.bufferedReader().readText()
    process.waitFor() to output
} catch (e: IOException) {
    -1 to (e.message ?: "cannot start ${command.first()}")
}

private fun escape(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

private fun fontconfig(body: List<String>): String = buildString {
    appendLine("""<?xml version="1.0"?>""")
    appendLine("""<!DOCTYPE fontconfig SYSTEM "urn:fontconfig:fonts.dtd">""")
    appendLine("<fontconfig>")
    body.forEach { appendLine("  $it") }
    appendLine("</fontconfig>")
}

private fun directoryLines(directories: List<File>): List<String> =
    directories.map { "<dir>${escape(it.absolutePath)}</dir>" }

/**
 * The fontconfig file of a golden run: the declared directories and how glyphs are rasterised.
 * Which family stands in for which is left to fontconfig, so that the pictures are not styled by
 * the tool.
 */
internal fun goldenFontsConfig(directories: List<File>): String = fontconfig(
    directoryLines(directories) + listOf(
        """<cachedir prefix="xdg">fontconfig</cachedir>""",
        """<match target="font">""",
        """  <edit name="antialias" mode="assign"><bool>true</bool></edit>""",
        """  <edit name="hinting" mode="assign"><bool>true</bool></edit>""",
        """  <edit name="hintstyle" mode="assign"><const>hintslight</const></edit>""",
        """  <edit name="rgba" mode="assign"><const>none</const></edit>""",
        """  <edit name="embeddedbitmap" mode="assign"><bool>false</bool></edit>""",
        """</match>""",
    ),
)

/**
 * The fontconfig file of the atlas window: the declared directories before what [system] sets up.
 * The system files in [hidden] are left out, so that a newer copy of a declared family installed
 * on the machine does not win over the declared one.
 */
internal fun previewFontsConfig(directories: List<File>, system: String, hidden: List<String>): String {
    val rejected = if (hidden.isEmpty()) {
        emptyList()
    } else {
        listOf("<selectfont><rejectfont>") + hidden.map { "  <glob>${escape(it)}</glob>" } +
            "</rejectfont></selectfont>"
    }
    return fontconfig(
        directoryLines(directories) +
            """<include ignore_missing="yes">${escape(system)}</include>""" +
            rejected,
    )
}

/** The names a line of `%{family}` lists. */
private fun families(line: String): List<String> = line.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

/**
 * The font files [system] sets up whose family one of [directories] declares too. Asks the
 * fontconfig tools; [warn]s and answers with none when they are not there.
 */
internal fun systemCopies(directories: List<File>, system: String, warn: (String) -> Unit): List<String> {
    if (directories.isEmpty()) return emptyList()
    val scan = run(listOf("fc-scan", "--format", "%{family}\n") + directories.map { it.absolutePath })
    val list = run(listOf("fc-list", "--format", "%{file}\t%{family}\n"), mapOf("FONTCONFIG_FILE" to system))
    if (scan.first != 0 || list.first != 0) {
        warn("atlas fonts: fc-scan or fc-list failed, so a newer system copy of a declared font may win in the window")
        return emptyList()
    }
    val declared = scan.second.lines().flatMap(::families).toSet()
    val own = directories.map { it.absolutePath + "/" }
    return list.second.lines()
        .filter { '\t' in it }
        .map { it.substringBefore('\t') to families(it.substringAfter('\t')) }
        .filter { (file, names) -> own.none(file::startsWith) && names.any { it in declared } }
        .map { it.first }
        .distinct()
        .sorted()
}
