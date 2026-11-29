package dev.knshell.atlas.gradle

import org.gradle.api.Action

/** The `fonts { }` block of `atlas { }`: fonts taken from the network. */
class FontDownloads internal constructor(private val into: MutableList<FontDownload>) {
    /** A font file (`.ttf`, `.otf`, `.ttc`) or a `.zip` or `.tar*` archive of them at [url]. */
    fun url(url: String) {
        into += FontDownload(url)
    }

    fun url(url: String, configure: Action<FontDownload>) {
        into += FontDownload(url).also { configure.execute(it) }
    }
}

/** One download. */
class FontDownload internal constructor(val url: String) {
    /**
     * The SHA-256 of the file at [url]. Optional: without it the build says what it is, so that it
     * can be written here, and a file that changes at its address goes unnoticed.
     */
    var sha256: String? = null

    internal val includes = mutableListOf<String>()

    /**
     * Takes from an archive only the fonts whose file name matches one of [patterns] (`*` and `?`
     * stand for any characters). Without it every font of the archive.
     */
    fun include(vararg patterns: String) {
        includes += patterns
    }

    /** As the task keeps it: an input of the build has to be plain text. */
    internal fun encoded(): String = (listOf(url, sha256.orEmpty()) + includes).joinToString("\t")
}
