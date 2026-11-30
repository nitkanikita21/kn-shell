package dev.knshell.app.core.surfaces

/** Which monitors a surface is shown on. */
sealed interface OutputTarget {
    /** One surface, on the monitor the compositor chooses. */
    data object Default : OutputTarget

    /** A surface on every monitor, opened and closed as monitors come and go. */
    data object All : OutputTarget

    /** A surface on the monitor [connector] (`DP-1`), only while it is plugged in. */
    data class Named(val connector: String) : OutputTarget

    /**
     * The outputs to open a surface on, given the [connectors] of the monitors there are now; `null`
     * stands for the compositor's choice.
     */
    fun resolve(connectors: List<String>): List<String?> = when (this) {
        Default -> listOf(null)
        All -> connectors
        is Named -> if (connector in connectors) listOf(connector) else emptyList()
    }

    companion object {
        /** `"*"` is every monitor, anything else a connector. */
        fun parse(text: String): OutputTarget = if (text == "*") All else Named(text)
    }
}
