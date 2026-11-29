package dev.knshell.atlas.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.plugin.mpp.Executable
import java.io.File
import java.util.Properties

/** Name of the file beside the executable that tells the running atlas about its fonts. */
private const val FONTS_FILE = "atlas-fonts.properties"
private const val SYSTEM_CONFIG = "/etc/fonts/fonts.conf"

/** What [AtlasFonts] found, as the golden configuration needs it. */
internal class FontsResult(
    /** The fontconfig file of a golden run; `null` when it has the system fonts or none can be made. */
    val golden: String?,
    /** Which fonts a golden run has: a digest of the files, or `system`. */
    val digest: String,
    /** Why a golden run would draw with the wrong fonts. */
    val problem: String?,
) {
    companion object {
        fun read(file: File): FontsResult {
            val properties = Properties().apply { file.reader().use(::load) }
            return FontsResult(
                golden = properties.getProperty("golden"),
                digest = properties.getProperty("digest") ?: "system",
                problem = properties.getProperty("problem"),
            )
        }
    }
}

/**
 * Gets the declared fonts and writes the fontconfig files that show them: to a golden run those
 * only, to the atlas window those before the system's.
 */
abstract class AtlasFonts : DefaultTask() {
    @get:Input
    abstract val directories: ListProperty<String>

    @get:Input
    abstract val downloads: ListProperty<String>

    @get:Input
    abstract val offline: Property<Boolean>

    /** The fontconfig file the window starts from. */
    @get:Input
    abstract val systemConfig: Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val directoryFiles: ConfigurableFileCollection

    @get:Internal
    abstract val cache: DirectoryProperty

    @get:OutputDirectory
    abstract val work: DirectoryProperty

    @get:OutputFile
    abstract val result: RegularFileProperty

    init {
        // A download that failed is tried again, and the system fonts change under the build.
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun collect() {
        val into = work.get().asFile.apply { mkdirs() }
        val properties = Properties()
        val declared = directories.get().map(::File)
        val wanted = downloads.get().map(DownloadSpec::decode)
        if (declared.isEmpty() && wanted.isEmpty()) {
            properties.setProperty("digest", "system")
        } else {
            val warn: (String) -> Unit = { logger.warn(it) }
            val fonts = FontStore(cache.get().asFile, into, offline.get(), warn).collect(declared, wanted)
            if (fonts.directories.isNotEmpty()) {
                val system = systemConfig.get()
                val preview = into.resolve("preview.conf")
                preview.writeText(
                    previewFontsConfig(fonts.directories, system, systemCopies(fonts.directories, system, warn)),
                )
                properties.setProperty("preview", preview.absolutePath)
            }
            if (fonts.problems.isEmpty()) {
                val golden = into.resolve("golden.conf")
                golden.writeText(goldenFontsConfig(fonts.directories))
                properties.setProperty("golden", golden.absolutePath)
                properties.setProperty("digest", fonts.digest())
            } else {
                val problem = "fonts are missing: ${fonts.problems.joinToString("; ")}"
                properties.setProperty("problem", problem)
                logger.warn("atlas fonts: $problem")
                logger.warn("atlas fonts: the atlas runs with what there is; golden runs need all of them")
            }
        }
        result.get().asFile.outputStream().use { properties.store(it, null) }
    }
}

internal fun addFontsTask(project: Project, binary: Executable, extension: AtlasExtension): TaskProvider<AtlasFonts> =
    project.tasks.register("atlasFonts", AtlasFonts::class.java) { task ->
        task.description = "Gets the fonts of the atlas and tells it and its golden run about them."
        val directories = extension.fontDirectories.map { project.file(it) }
        task.directories.set(directories.map { it.absolutePath })
        directories.forEach { task.directoryFiles.from(project.fileTree(it)) }
        task.downloads.set(extension.fontDownloads.map { it.encoded() })
        task.offline.set(project.gradle.startParameter.isOffline)
        task.systemConfig.set(System.getenv("FONTCONFIG_FILE") ?: SYSTEM_CONFIG)
        task.cache.set(File(project.gradle.gradleUserHomeDir, "caches/kn-atlas-fonts"))
        task.work.set(project.layout.buildDirectory.dir("atlas-fonts"))
        task.result.set(File(binary.outputDirectory, FONTS_FILE))
    }
