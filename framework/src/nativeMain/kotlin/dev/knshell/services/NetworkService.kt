// Network service: throughput, interface, SSID, signal strength and connection type.

package dev.knshell.services

import dev.knshell.core.NetworkListener
import dev.knshell.core.NetworkState
import dev.knshell.core.subscribeNetwork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Live network throughput (RX/TX bytes per second, all non-loopback interfaces). */
class NetworkService() : RustService() {

    private val mutable = MutableStateFlow(
        NetworkState(
            rxBytesPerSec = 0uL,
            txBytesPerSec = 0uL,
            totalRxBytes = 0uL,
            totalTxBytes = 0uL,
            `interface` = "",
            connectionType = "disconnected",
            ssid = "",
            signalStrength = 0,
            ipAddress = "",
        ),
    )

    /** Latest throughput and connection state. */
    val state: StateFlow<NetworkState> = mutable.asStateFlow()

    override fun subscribe(): Subscription {
        val listener = object : NetworkListener {
            override fun onNetwork(state: NetworkState) {
                mutable.value = state
            }
        }
        return Subscription(listener, subscribeNetwork(listener))
    }
}
