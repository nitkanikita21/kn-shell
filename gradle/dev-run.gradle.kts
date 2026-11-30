// The `dev` task of an application module: its debug executable, built and run. Under a continuous
// build (`./gradlew -t dev`) the running application is replaced after every build that changed it,
// and stopped when the continuous build ends. A failed build leaves the previous one running.
//
// Apply after the `kotlin { }` block: `apply(from = rootProject.file("gradle/dev-run.gradle.kts"))`.

import org.gradle.deployment.internal.Deployment
import org.gradle.deployment.internal.DeploymentHandle
import org.gradle.deployment.internal.DeploymentRegistry
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * A running application. Gradle keeps it from one build of a continuous build to the next and stops
 * it when that ends; this is the interface Gradle's own reloading run tasks use, which is internal.
 */
abstract class RunningApp @Inject constructor() : DeploymentHandle {
    private var process: Process? = null
    private var stamp = ""

    override fun isRunning(): Boolean = process?.isAlive == true

    override fun start(deployment: Deployment) = Unit

    /** Runs [executable] with [environment] added, unless that very build of it is running already. */
    fun show(executable: File, environment: Map<String, String>) {
        val build = "${executable.lastModified()} ${executable.length()} $environment"
        if (build == stamp && isRunning) return
        stop()
        stamp = build
        val started = ProcessBuilder(executable.absolutePath)
            .redirectErrorStream(true)
            .apply { environment().putAll(environment) }
            .start()
        process = started
        println("[dev] running ${executable.name}, pid ${started.pid()}")
        thread(isDaemon = true, name = "dev-output") {
            // A stream that closes under the reader is the application being stopped.
            runCatching { started.inputStream.bufferedReader().forEachLine { println(it) } }
            if (process === started) println("[dev] ${executable.name} ended with status ${started.waitFor()}")
        }
    }

    /** Ends the application and what it started. */
    override fun stop() {
        val running = process ?: return
        process = null
        val family = running.descendants().toList() + running.toHandle()
        family.forEach { it.destroy() }
        if (!running.waitFor(2, TimeUnit.SECONDS)) family.forEach { it.destroyForcibly() }
    }
}

abstract class DevRun : DefaultTask() {
    @get:InputFile
    abstract val executable: RegularFileProperty

    @get:Input
    abstract val variables: MapProperty<String, String>

    @get:Input
    abstract val continuous: Property<Boolean>

    @get:Inject
    abstract val deployments: DeploymentRegistry

    @TaskAction
    fun run() {
        val file = executable.get().asFile
        if (continuous.get()) {
            val app = deployments.get(path, RunningApp::class.java)
                ?: deployments.start(path, DeploymentRegistry.ChangeBehavior.NONE, RunningApp::class.java)
            app.show(file, variables.get())
            return
        }
        // A single build runs the application to its end, like any run task.
        val process = ProcessBuilder(file.absolutePath)
            .redirectErrorStream(true)
            .apply { environment().putAll(variables.get()) }
            .start()
        try {
            process.inputStream.bufferedReader().forEachLine { println(it) }
            val status = process.waitFor()
            if (status != 0) throw GradleException("${file.name} ended with status $status")
        } finally {
            // The build was cancelled while the application ran.
            if (process.isAlive) {
                process.descendants().forEach { it.destroy() }
                process.destroy()
            }
        }
    }
}

/** Environment of the run tasks: `-Pdemo` asks the shell for the demo window of the kit. */
val runVariables: Map<String, String> =
    if (providers.gradleProperty("demo").isPresent) mapOf("KN_SHELL_DEMO" to "1") else emptyMap()

tasks.register<DevRun>("dev") {
    group = "application"
    description = "Builds and runs the debug executable; with -t, restarts it after every change."
    dependsOn("linkDebugExecutableLinuxX64")
    executable.set(layout.buildDirectory.file("bin/linuxX64/debugExecutable/${project.name}.kexe"))
    variables.set(runVariables)
    continuous.set(gradle.startParameter.isContinuous)
    // Whether to restart is decided from the executable itself.
    outputs.upToDateWhen { false }
}

tasks.withType<Exec>().matching { it.name.startsWith("run") && "Executable" in it.name }.configureEach {
    runVariables.forEach { (name, value) -> environment(name, value) }
}
