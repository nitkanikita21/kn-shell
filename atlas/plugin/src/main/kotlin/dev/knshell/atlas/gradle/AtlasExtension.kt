package dev.knshell.atlas.gradle

import org.gradle.api.Action
import java.io.File

/**
 * Configuration of the `dev.knshell.atlas` plugin. Every story group, canvas and controls declared
 * as a top level `val` in `src/linuxX64Atlas/kotlin` that is not private is in the atlas; nothing
 * lists them.
 *
 * ```kotlin
 * atlas {
 *     title = "My kit"                   // default: the name of the module
 *     categories("Showcase", "Form")     // these headings first, the others by name
 *
 *     fonts("src/fonts")                 // font files of the module
 *     fonts {                            // and from the network
 *         url("https://example.org/Sans.tar.xz") {
 *             sha256 = "…"
 *             include("*-Regular.ttf")
 *         }
 *     }
 * }
 * ```
 */
open class AtlasExtension {
    /** What the window of the atlas is called after; the name of the module when unset. */
    var title: String? = null

    internal val categoryOrder = mutableListOf<String>()

    /** The headings of the sidebar that come first, in this order. */
    fun categories(vararg names: String) {
        categoryOrder.addAll(names)
    }

    /**
     * Fully qualified `main` of a catalog that is written by hand, declared in
     * `src/linuxX64Atlas/kotlin`. When unset the atlas starts the generated one. The generated list
     * is `dev.knshell.atlas.generated.atlasCatalog` either way.
     */
    var entryPoint: String? = null

    /**
     * The dependency that provides the atlas DSL and runner, in any notation `implementation()`
     * accepts. When unset, the project `:atlas:core` of this build is used if there is one.
     */
    var core: Any? = null

    /** Where the golden pictures of the module live; `<module>/atlas-goldens` when unset. */
    var goldenDir: File? = null

    /**
     * The pixels a golden picture has for each logical pixel of its story. Two keep the pictures
     * sharp on a scaled screen; one is quicker. Pictures of different scales are not comparable.
     */
    var goldenScale: Int = 2

    /**
     * How many processes share a golden run, for every machine that does not say otherwise: the line
     * `atlas.goldenWorkers=N` of `local.properties` or `-Patlas.goldenWorkers=N` wins. Unset, four,
     * or half the processors of a machine with fewer than eight.
     */
    var goldenWorkers: Int? = null

    /** The `headless-compositor` binary golden runs render under; that of `:headless-compositor` when unset. */
    var compositor: File? = null

    internal val fontDirectories = mutableListOf<Any>()
    internal val fontDownloads = mutableListOf<FontDownload>()

    /**
     * Directories of font files, relative to the module. The fonts declared here and in `fonts { }`
     * are the only ones a golden run has; the atlas window has them besides the system fonts, and
     * prefers them. With none declared both use the system fonts.
     */
    fun fonts(vararg directories: String) {
        fontDirectories.addAll(directories)
    }

    fun fonts(directory: File) {
        fontDirectories += directory
    }

    /** Fonts taken from the network, kept in the Gradle user home between builds. */
    fun fonts(configure: Action<FontDownloads>) {
        configure.execute(FontDownloads(fontDownloads))
    }
}
