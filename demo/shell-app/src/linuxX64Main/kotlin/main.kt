import dev.knshell.app.core.AppScope
import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.ShellCommands
import dev.knshell.app.core.config.KdlConfigService
import dev.knshell.app.core.di.initKoin
import dev.knshell.app.core.ipc.UnixIpcServer
import dev.knshell.app.core.ipc.ipcSocketPath
import dev.knshell.app.core.ipc.isServerAlive
import dev.knshell.app.core.ipc.send
import dev.knshell.app.core.services.ServiceUsage
import dev.knshell.app.core.surfaces.ShellScopeHost
import dev.knshell.app.core.surfaces.SurfaceManager
import dev.knshell.app.feature.bar.BarSurfaces
import dev.knshell.app.feature.bar.barModule
import dev.knshell.app.feature.media.mediaModule
import dev.knshell.app.feature.system.systemModule
import dev.knshell.app.feature.theme.ShellTheme
import dev.knshell.app.feature.theme.ThemeService
import dev.knshell.app.feature.theme.themeModule
import dev.knshell.app.feature.window.windowModule
import dev.knshell.app.feature.workspaces.workspacesModule
import dev.knshell.services.ShellService
import dev.knshell.shell.Shell
import kotlin.system.exitProcess
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.mp.KoinPlatform
import platform.posix._IONBF
import platform.posix.fputs
import platform.posix.setvbuf
import platform.posix.stderr
import platform.posix.stdout

private const val USAGE = """usage:
  shell-app.kexe                    run the shell
  shell-app.kexe msg <command…>     send a command to the running shell, e.g. msg bar toggle
  shell-app.kexe msg help           list the commands
  shell-app.kexe -h | --help        show this help"""

/**
 * The composition root: the only place that reads Koin and wires the features together.
 * Features never look each other up; the dependencies are resolved here and passed down as
 * parameters.
 *
 * Three modes: no arguments runs the shell; `msg <command…>` is the CLI client for the running shell,
 * which starts neither Koin nor GTK; `-h` and `--help` print the usage.
 */
fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        null -> runShell()
        "msg" -> exitProcess(runClient(args.drop(1)))
        "-h", "--help" -> {
            println(USAGE)
            exitProcess(0)
        }
        else -> {
            printErr("shell-app: unknown argument \"${args[0]}\"\n$USAGE")
            exitProcess(2)
        }
    }
}

/** Sends [tokens] to the running shell and prints its reply. Returns the process exit code. */
private fun runClient(tokens: List<String>): Int {
    val reply = send(ipcSocketPath(), tokens)
    if (reply.ok) {
        if (reply.text.isNotEmpty()) println(reply.text)
    } else {
        printErr(reply.text)
    }
    return if (reply.ok) 0 else 1
}

@OptIn(ExperimentalForeignApi::class)
private fun runShell() {
    // Line/time-accurate logs: without this, stdout is fully buffered when piped and the
    // startup timings (and crash output) arrive in chunks.
    setvbuf(stdout, null, _IONBF, 0u)

    val socket = ipcSocketPath()
    if (isServerAlive(socket)) {
        printErr("kn-shell is already running")
        exitProcess(1)
    }

    println("[shell-app] hello world")

    initKoin(listOf(themeModule, workspacesModule, systemModule, windowModule, mediaModule, barModule))
    val koin = KoinPlatform.getKoin()
    val bus = koin.get<CommandBus>().apply { koin.getAll<CommandProvider>().forEach(::register) }
    // The config and the theme run for the whole process; the framework services run only while a
    // widget shows them (ServiceUsage).
    koin.get<KdlConfigService>().start()
    val theme = koin.get<ThemeService>().apply { start() }
    val bars = koin.get<BarSurfaces>()
    val app = koin.get<AppScope>()
    val server = UnixIpcServer(socket, app, bus)

    // The windows follow the config: they open and close at runtime, so the shell does not end when
    // the last one closes (a config without bars is valid).
    try {
        Shell.run(exitWithLastWindow = false) {
            val surfaces = SurfaceManager(ShellScopeHost(this)) { content -> ShellTheme(theme) { content() } }
            val usage = ServiceUsage.on(coroutineScope)
            bars.attach(surfaces, monitors, usage, coroutineScope)
            bus.register(ShellCommands(this, usage, koin.getAll<ShellService>()))
            server.start()
        }
    } finally {
        // Runs after the loop has quit, so a `shell quit` reply in flight is written before the socket goes.
        server.stop()
    }
    println("[shell-app] bye")
}

/** Writes [text] and a newline to stderr. */
@OptIn(ExperimentalForeignApi::class)
private fun printErr(text: String) {
    fputs("$text\n", stderr)
}
