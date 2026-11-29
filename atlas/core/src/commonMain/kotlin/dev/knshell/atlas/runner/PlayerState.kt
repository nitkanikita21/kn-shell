// ---------------------------------------------------------------------------
// Where the player of a story's script is: which run it watches, the moment, whether it moves by
// itself and how large it draws.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class PlayerState {
    /** The case being watched, for a matrix that ran its script once per cell; `null` picks one. */
    var case by mutableStateOf<String?>(null)
        private set

    /** The moment asked for; `null` until the user chooses one. */
    private var chosen by mutableStateOf<Int?>(null)

    var playing by mutableStateOf(false)
        private set

    /** How many times larger than life the frames are drawn. */
    var zoom by mutableStateOf(1)

    /** The snapshot shown in place of the frame; `null` shows the frame. */
    var snapshot by mutableStateOf<String?>(null)

    /** The moments of the case on screen, and the one that failed; the view reports them. */
    private var count by mutableStateOf(0)
    private var failed by mutableStateOf<Int?>(null)

    /** The moment on screen: the chosen one, else where the script failed, else the start. */
    val moment: Int get() = (chosen ?: failed ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))

    fun show(count: Int, failed: Int?) {
        this.count = count
        this.failed = failed
    }

    fun watch(case: String) {
        reset()
        this.case = case
    }

    /** Goes to [moment] and stays there. */
    fun go(moment: Int) {
        playing = false
        snapshot = null
        chosen = moment.coerceIn(0, (count - 1).coerceAtLeast(0))
    }

    fun step(by: Int) = go(moment + by)

    /** Starts or stops moving; from the last moment it starts over. */
    fun toggle() {
        if (playing) {
            playing = false
            return
        }
        if (moment >= count - 1) go(0) else go(moment)
        playing = count > 1
    }

    /** One tick of playing; stops at the end. */
    fun advance() {
        if (!playing) return
        val next = moment + 1
        if (next < count) {
            snapshot = null
            chosen = next
        }
        if (next >= count - 1) playing = false
    }

    fun reset() {
        case = null
        chosen = null
        playing = false
        snapshot = null
    }
}
