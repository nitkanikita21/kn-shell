package dev.knshell.app.core.config

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The configuration of the shell, kept live from the config file. */
interface ConfigService {
    val config: StateFlow<ShellConfig>

    /** What is wrong with the config file, or null. While it is set, [config] is the last valid one. */
    val problem: StateFlow<String?>
}

/** A fixed configuration: the defaults in code, for tests and when no config file is read. */
class StaticConfigService(initial: ShellConfig) : ConfigService {
    override val config: StateFlow<ShellConfig> = MutableStateFlow(initial).asStateFlow()
    override val problem: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()
}
