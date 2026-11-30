// Default-sink volume service: subscribes to the Rust `VolumeListener`, exposes `state` and
// `setVolume`.

package dev.knshell.services

import dev.knshell.core.VolumeListener
import dev.knshell.core.subscribeVolume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Default sink volume in percent (0-150). */
class AudioService() : RustService() {

    private val mutable = MutableStateFlow(0)

    /** Current default-sink volume, in percent (0-150). */
    val state: StateFlow<Int> = mutable.asStateFlow()

    override fun subscribe(): Subscription {
        val listener = object : VolumeListener {
            override fun onVolume(volume: Int) {
                mutable.value = volume
                println("[services/audio] default sink volume = $volume%")
            }
        }
        return Subscription(listener, subscribeVolume(listener))
    }

    /** Sets the default sink volume (0-150 %). */
    fun setVolume(volume: Int) = dev.knshell.core.setVolume(volume)
}
