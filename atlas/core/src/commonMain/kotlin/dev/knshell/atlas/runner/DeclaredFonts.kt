// ---------------------------------------------------------------------------
// The fonts a module declares in `atlas { fonts … }`: the build writes beside the executable which
// fontconfig file shows them, and the window starts from it. A golden run gets its own through the
// environment it is started with.
// ---------------------------------------------------------------------------

@file:OptIn(ExperimentalForeignApi::class)

package dev.knshell.atlas.runner

import dev.knshell.atlas.runner.golden.readText
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.setenv

/** Name of the file beside the executable that tells about the fonts. */
private const val FONTS_FILE = "atlas-fonts.properties"

/**
 * The fontconfig file the window uses, from the text of a Java properties file as the build writes
 * it, or `null` when no fonts are declared.
 */
internal fun previewFontsConfig(properties: String): String? = properties.lineSequence()
    .firstOrNull { it.startsWith("preview=") }
    ?.substringAfter('=')
    ?.let(::unescapeProperty)
    ?.takeIf { it.isNotBlank() }

/** Java writes `\:`, `\=`, `\\` and `\uXXXX` into such a file. */
private fun unescapeProperty(value: String): String = buildString {
    var at = 0
    while (at < value.length) {
        val character = value[at]
        if (character != '\\' || at + 1 >= value.length) {
            append(character)
            at++
            continue
        }
        val next = value[at + 1]
        val code = if (next == 'u' && at + 6 <= value.length) value.substring(at + 2, at + 6).toIntOrNull(16) else null
        if (code != null) {
            append(code.toChar())
            at += 6
        } else {
            append(next)
            at += 2
        }
    }
}

/**
 * Points fontconfig at the declared fonts of the atlas at [executable]. Must come before anything
 * draws text: fontconfig reads its setup once.
 */
internal fun useDeclaredFonts(executable: String) {
    val directory = executable.substringBeforeLast('/')
    val config = readText("$directory/$FONTS_FILE")?.let(::previewFontsConfig) ?: return
    // The file is in the build directory, which a `clean` may have emptied.
    if (readText(config) != null) setenv("FONTCONFIG_FILE", config, 1)
}
