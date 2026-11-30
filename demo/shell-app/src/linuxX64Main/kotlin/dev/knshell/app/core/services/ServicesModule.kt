package dev.knshell.app.core.services

import dev.knshell.services.AudioService
import dev.knshell.services.BatteryService
import dev.knshell.services.CpuService
import dev.knshell.services.DisksService
import dev.knshell.services.GpuService
import dev.knshell.services.HyprlandService
import dev.knshell.services.MediaService
import dev.knshell.services.MemoryService
import dev.knshell.services.NetworkService
import dev.knshell.services.NotificationsService
import dev.knshell.services.SensorsService
import dev.knshell.services.ShellService
import dev.knshell.services.SpectrumService
import dev.knshell.services.WindowsService
import dev.knshell.services.WorkspacesService
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * The framework services, each as a Koin singleton.
 *
 * Koin owns the only instance of every framework service; the app never goes through the
 * framework's `Services` locator, which would create a second subscription to Rust. Every service keeps its concrete
 * registration (`get<WindowsService>()` still works) and is additionally bound to [ShellService],
 * so the whole collection is reachable via `getAll<ShellService>()` or `get<Set<ShellService>>()`.
 */
val servicesModule = module {
    single { WindowsService() } bind ShellService::class
    single { AudioService() } bind ShellService::class
    single { MediaService() } bind ShellService::class
    single { WorkspacesService() } bind ShellService::class
    single { CpuService() } bind ShellService::class
    single { MemoryService() } bind ShellService::class
    single { GpuService() } bind ShellService::class
    single { DisksService() } bind ShellService::class
    single { SensorsService() } bind ShellService::class
    single { SpectrumService() } bind ShellService::class
    single { BatteryService() } bind ShellService::class
    single { HyprlandService() } bind ShellService::class
    single { NetworkService() } bind ShellService::class
    single { NotificationsService() } bind ShellService::class

    // The same singletons collected once, so the whole set can be injected as a value.
    single<Set<ShellService>> { getAll<ShellService>().toSet() }
}
