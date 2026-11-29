package dev.knshell.atlas.gradle

import com.google.devtools.ksp.gradle.KspExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.Exec
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType

/**
 * Adds the Atlas to a Kotlin Multiplatform module with a `linuxX64` target:
 *
 *  - the compilation `atlas` (sources in `src/linuxX64Atlas/kotlin`), which sees the internals of
 *    `main` and keeps the stories out of the application binary;
 *  - the debug executable `atlas`, and with it `linkAtlasDebugExecutableLinuxX64` and
 *    `runAtlasDebugExecutableLinuxX64` (the `atlas-mcp` tool finds atlases by that run task);
 *  - the catalog and the `main`, written by a symbol processor from what the atlas sources declare;
 *  - the task `runAtlas`; `-Pstory=Group/Entry` opens that story;
 *  - the task `atlasFonts`, which gets the fonts of `atlas { fonts … }` (see [AtlasFonts]);
 *  - the tasks `atlasGoldenCheck` and `atlasGoldenRecord` (see [addGoldenTasks]).
 *
 * Linker options the module's own libraries need belong to the module: configure them for every
 * executable (`binaries.withType<Executable>().configureEach { … }`) and the atlas gets them too.
 */
class AtlasPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create("atlas", AtlasExtension::class.java)

        val targets = mutableListOf<KotlinNativeTarget>()

        project.pluginManager.withPlugin(MULTIPLATFORM_PLUGIN) {
            // Before the compilation, so that KSP gives it a configuration for processors.
            project.pluginManager.apply(KSP_PLUGIN)
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            // `configureEach` runs as `linuxX64 { }` creates the target, so the compilation and
            // the executable exist before the build script's own block touches them.
            kotlin.targets.withType(KotlinNativeTarget::class.java).configureEach { target ->
                if (target.konanTarget.name == LINUX_X64) {
                    addAtlas(target)
                    addProcessor(project, target)
                    targets += target
                }
            }
        }
        // The build script configures the extension only after this plugin was applied.
        project.afterEvaluate {
            if (targets.isEmpty()) {
                project.logger.warn(
                    "dev.knshell.atlas: ${project.path} has no linuxX64 target of $MULTIPLATFORM_PLUGIN, " +
                        "so no atlas was added",
                )
            }
            targets.forEach { configure(project, it, extension) }
            // One atlas per module: the golden tasks belong to the first linuxX64 target.
            targets.firstOrNull()?.let {
                val binary = it.binaries.getExecutable("atlas", NativeBuildType.DEBUG)
                val fonts = addFontsTask(project, binary, extension)
                // The window needs its fonts however the atlas is built and started.
                binary.linkTaskProvider.configure { link -> link.finalizedBy(fonts) }
                addGoldenTasks(project, binary, extension, fonts)
            }
        }
        addRunTasks(project)
    }

    private fun addAtlas(target: KotlinNativeTarget) {
        val atlas: KotlinNativeCompilation = target.compilations.create("atlas")
        atlas.associateWith(target.compilations.getByName("main"))

        target.binaries.executable("atlas", listOf(NativeBuildType.DEBUG)) {
            compilation = atlas
            // GTK from the host needs newer glibc symbols than Kotlin/Native's sysroot has.
            linkerOpts("--allow-shlib-undefined")
        }
    }

    private fun configure(project: Project, target: KotlinNativeTarget, extension: AtlasExtension) {
        target.binaries.getExecutable("atlas", NativeBuildType.DEBUG).entryPoint =
            extension.entryPoint ?: GENERATED_MAIN
        configureProcessor(project, target, extension)

        val core = extension.core ?: project.rootProject.findProject(DEFAULT_CORE)?.let {
            project.dependencies.project(mapOf("path" to DEFAULT_CORE))
        }
        if (core == null) {
            project.logger.warn("dev.knshell.atlas: no $DEFAULT_CORE project; set `atlas { core = … }`")
        } else {
            val atlas = target.compilations.getByName("atlas")
            project.dependencies.add(atlas.defaultSourceSet.implementationConfigurationName, core)
        }
    }

    /**
     * Gives the atlas compilation of [target] the processor that writes its catalog. It has to be
     * there as soon as the configuration is: KSP reads what is in it before the build script ends.
     */
    private fun addProcessor(project: Project, target: KotlinNativeTarget) {
        if (project.rootProject.findProject(DEFAULT_PROCESSOR) == null) return
        project.configurations.matching { it.name == processorConfiguration(target) }.configureEach {
            it.dependencies.add(project.dependencies.project(mapOf("path" to DEFAULT_PROCESSOR)))
        }
    }

    /** `kspLinuxX64Atlas` for the compilation `atlas` of the target `linuxX64`. */
    private fun processorConfiguration(target: KotlinNativeTarget): String =
        "ksp" + target.name.replaceFirstChar { it.uppercase() } + "Atlas"

    /** What the processor is told; the build script has set the extension by now. */
    private fun configureProcessor(project: Project, target: KotlinNativeTarget, extension: AtlasExtension) {
        val processor = project.configurations.findByName(processorConfiguration(target))
        if (processor == null || processor.dependencies.isEmpty()) {
            project.logger.warn(
                "dev.knshell.atlas: no $DEFAULT_PROCESSOR project; add the processor to " +
                    "`${processorConfiguration(target)}` in `dependencies { }`",
            )
        }
        val ksp = project.extensions.getByType(KspExtension::class.java)
        ksp.arg("atlas.title", extension.title ?: project.name)
        ksp.arg("atlas.categories", extension.categoryOrder.joinToString("|"))
    }

    private fun addRunTasks(project: Project) {
        project.tasks.register("runAtlas") {
            it.group = "application"
            it.description = "Builds and launches the Atlas component catalog (debug)."
            it.dependsOn(RUN_TASK)
        }
        // The Kotlin run task has no `--args`.
        val story = project.providers.gradleProperty("story")
        project.tasks.withType(Exec::class.java).matching { it.name == RUN_TASK }.configureEach { task ->
            story.orNull?.let { task.args("--story", it) }
        }
    }

    private companion object {
        const val MULTIPLATFORM_PLUGIN = "org.jetbrains.kotlin.multiplatform"
        const val LINUX_X64 = "linux_x64"
        const val DEFAULT_CORE = ":atlas:core"
        const val DEFAULT_PROCESSOR = ":atlas:processor"
        const val KSP_PLUGIN = "com.google.devtools.ksp"
        const val GENERATED_MAIN = "dev.knshell.atlas.generated.main"
        const val RUN_TASK = "runAtlasDebugExecutableLinuxX64"
    }
}
