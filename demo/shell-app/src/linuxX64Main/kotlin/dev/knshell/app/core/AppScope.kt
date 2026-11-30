package dev.knshell.app.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The coroutine scope of the whole process: background work of the app's services runs here. */
class AppScope : CoroutineScope {
    override val coroutineContext = SupervisorJob() + Dispatchers.Default
}
