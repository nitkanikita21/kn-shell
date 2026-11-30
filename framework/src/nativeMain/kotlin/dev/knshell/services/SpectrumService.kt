// CAVA spectrum service: 16 bins, each 0..100, ~30 fps.

package dev.knshell.services

import dev.knshell.core.SpectrumListener
import dev.knshell.core.subscribeSpectrum
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** CAVA audio spectrum: 16 bins, each 0..100, updated at ~30 fps. */
class SpectrumService() : RustService() {

    private val mutable = MutableStateFlow(List(16) { 0 })

    /** Current bars, each 0..100. */
    val state: StateFlow<List<Int>> = mutable.asStateFlow()

    override fun subscribe(): Subscription {
        val listener = object : SpectrumListener {
            override fun onSpectrum(bars: List<Int>) {
                mutable.value = bars
            }
        }
        return Subscription(listener, subscribeSpectrum(listener))
    }
}
