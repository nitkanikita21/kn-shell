// Battery service: charge/status polled from `/sys/class/power_supply` by the Rust core.

package dev.knshell.services

import dev.knshell.core.BatteryListener
import dev.knshell.core.BatteryState
import dev.knshell.core.subscribeBattery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Battery charge/status from `/sys/class/power_supply` (Rust poll, 2 s). */
class BatteryService() : RustService() {

    private val mutable = MutableStateFlow(BatteryState(false, 0, false, "Unknown"))

    /** Latest battery state, pushed by the Rust poll. */
    val state: StateFlow<BatteryState> = mutable.asStateFlow()

    override fun subscribe(): Subscription {
        val listener = object : BatteryListener {
            override fun onBattery(state: BatteryState) {
                mutable.value = state
            }
        }
        return Subscription(listener, subscribeBattery(listener))
    }
}
