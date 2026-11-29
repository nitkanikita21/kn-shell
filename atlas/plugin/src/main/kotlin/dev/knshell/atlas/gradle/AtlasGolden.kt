package dev.knshell.atlas.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.plugin.mpp.Executable
import java.io.File
import java.util.Properties

/** Name of the file beside the executable that tells the running atlas how to do a golden run. */
private const val CONFIG_FILE = "atlas-golden.properties"
private const val COMPOSITOR_PROJECT = ":headless-compositor"

/**
 * Writes the `key=value` file the atlas reads from beside its executable.
 *
 * `env.KN_ATLAS_GOLDEN_FONTS` records which fonts a run draws with: a digest of the declared
 * files, or `system`. With fonts missing, `fontsProblem` says so instead and nothing may be drawn.
 */
abstract class WriteGoldenConfig : DefaultTask() {
    @get:Input
    abstract val entries: MapProperty<String, String>

    /** What the fonts task found. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val fonts: RegularFileProperty

    @get:OutputFile
    abstract val file: RegularFileProperty

    @TaskAction
    fun write() {
        val lines = LinkedHashMap(entries.get())
        val found = FontsResult.read(fonts.get().asFile)
        val problem = found.problem
        if (problem != null) {
            lines["fontsProblem"] = problem.replace('\n', ' ')
        } else {
            found.golden?.let { lines["env.FONTCONFIG_FILE"] = it }
            lines["env.KN_ATLAS_GOLDEN_FONTS"] = found.digest
        }
        file.get().asFile.writeText(lines.entries.joinToString("") { "${it.key}=${it.value}\n" })
    }
}

/**
 * The golden tasks of an atlas module:
 *
 *  - `atlasGoldenCheck` renders every story without a screen and compares it with its golden;
 *  - `atlasGoldenRecord` updates the goldens;
 *  - `-Pstory=Group/Entry` narrows either to one story, `-Pgoldens=<dir>` uses other goldens;
 *  - `-Patlas.goldenWorkers=N`, or that line in `local.properties`, says how many processes share a
 *    run on this machine, see [goldenWorkers].
 *
 * A run has the fonts declared in `atlas { fonts … }` and no others; without any, the system fonts.
 *
 * The environment the pictures are drawn in is defined here only. It is written beside the
 * executable, where both these tasks and the check the atlas window starts itself read it.
 */
internal fun addGoldenTasks(
    project: Project,
    binary: Executable,
    extension: AtlasExtension,
    fonts: TaskProvider<AtlasFonts>,
) {
    val root = project.rootProject
    val ownCompositor = extension.compositor
    if (ownCompositor == null && root.findProject(COMPOSITOR_PROJECT) == null) {
        project.logger.info("dev.knshell.atlas: no $COMPOSITOR_PROJECT project, so no golden tasks")
        return
    }
    val compositor = ownCompositor ?: root.file("headless-compositor/target/release/headless-compositor")

    val goldens = project.providers.gradleProperty("goldens").orNull?.let { root.file(it) }
        ?: extension.goldenDir
        ?: project.file("atlas-goldens")
    val build = project.layout.buildDirectory.get().asFile
    val output = File(build, "atlas-golden")
    val sandbox = File(build, "atlas-golden-env")

    // Everything that could change a pixel and comes from the machine is replaced.
    val environment = linkedMapOf(
        // Software rendering: the GPU and its driver play no part.
        "GSK_RENDERER" to "cairo",
        // The compositor's output has this many pixels for each logical one.
        "HEADLESS_COMPOSITOR_SCALE" to extension.goldenScale.toString(),
        "GDK_DPI_SCALE" to "1",
        "GTK_THEME" to "Default",
        // No desktop settings: not through the portal, not from dconf, not from settings.ini.
        "GDK_DEBUG" to "no-portals",
        "GSETTINGS_BACKEND" to "memory",
        "DBUS_SESSION_BUS_ADDRESS" to "disabled:",
        "GTK_A11Y" to "none",
        "LC_ALL" to "C.UTF-8",
        "XDG_CONFIG_HOME" to File(sandbox, "config").absolutePath,
        "XDG_CACHE_HOME" to File(sandbox, "cache").absolutePath,
    )

    val local = project.providers.fileContents(root.layout.projectDirectory.file("local.properties")).asText.orNull
    val workers = goldenWorkers(
        project.providers.gradleProperty(WORKERS_PROPERTY).orNull,
        local?.let { text -> Properties().apply { load(text.reader()) }.getProperty(WORKERS_PROPERTY) },
        extension.goldenWorkers,
        Runtime.getRuntime().availableProcessors(),
    )

    val configFile = File(binary.outputDirectory, CONFIG_FILE)
    val config = project.tasks.register("atlasGoldenConfig", WriteGoldenConfig::class.java) { task ->
        task.description = "Tells the atlas executable how to run its golden check."
        task.file.set(configFile)
        task.fonts.set(fonts.flatMap { it.result })
        task.entries.put("compositor", compositor.absolutePath)
        task.entries.put("goldens", goldens.absolutePath)
        task.entries.put("output", output.absolutePath)
        task.entries.put("workers", workers.toString())
        environment.forEach { (key, value) -> task.entries.put("env.$key", value) }
    }
    // Whoever builds the atlas (an IDE, `atlas-mcp` calling the link task) gets the file too.
    binary.linkTaskProvider.configure { link ->
        link.finalizedBy(config)
        if (ownCompositor == null) link.dependsOn("$COMPOSITOR_PROJECT:cargoBuild")
    }

    val story = project.providers.gradleProperty("story").orNull
    fun register(name: String, record: Boolean, summary: String) {
        project.tasks.register(name, Exec::class.java) { task ->
            task.group = "verification"
            task.description = summary
            task.dependsOn(binary.linkTaskProvider, config)
            task.workingDir = project.projectDir
            val command = mutableListOf(
                binary.outputFile.absolutePath,
                "--golden=${goldens.absolutePath}",
                "--golden-out=${output.absolutePath}",
            )
            if (workers > 1) {
                // That process draws nothing; it starts the compositors of its workers.
                command += listOf("--workers=$workers", "--compositor=${compositor.absolutePath}")
            } else {
                command.addAll(0, listOf(compositor.absolutePath, "--"))
            }
            if (record) command += "--record"
            if (story != null) command += "--story=$story"
            task.commandLine(command)
            task.doFirst {
                val lines = configFile.readLines()
                lines.firstOrNull { it.startsWith("fontsProblem=") }?.let {
                    // Pictures in other fonts would all differ, or worse, be recorded.
                    throw GradleException(it.substringAfter('='))
                }
                lines.filter { it.startsWith("env.") }
                    .forEach { line ->
                        task.environment(line.removePrefix("env.").substringBefore('='), line.substringAfter('='))
                    }
            }
        }
    }
    register("atlasGoldenCheck", record = false, "Renders every story without a screen and compares it with its golden.")
    register("atlasGoldenRecord", record = true, "Renders every story without a screen and updates the goldens.")
}
