// ---------------------------------------------------------------------------
// The keyboard of the atlas window. Shortcuts go by the physical key, so that they work whatever
// layout is switched on.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner

import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.ui.ZOOM_STEP
import dev.knshell.compose.Key
import dev.knshell.compose.KeyEvent
import dev.knshell.compose.Modifier
import dev.knshell.compose.onKey

/** The modifier of the atlas window that carries its shortcuts. */
internal fun shortcuts(service: AtlasHostService, golden: GoldenController): Modifier = Modifier
    // A question the atlas asks takes every key until it is answered.
    .onKey(capture = true) { handleQuestion(service, golden, it) }
    // Chords come before whatever has the focus, a story included.
    .onKey(capture = true) { handleChord(service, golden, it) }
    // A plain key is a shortcut only when nothing used it: a text field keeps what is typed.
    .onKey { handlePlainKey(service, it) }

/** While the atlas asks whether to check everything: Enter starts, Escape does not. */
private fun handleQuestion(service: AtlasHostService, golden: GoldenController, event: KeyEvent): Boolean {
    if (!service.view.confirmingCheck) return false
    when (event.key) {
        Key.Enter -> {
            service.view.confirmingCheck = false
            service.startCheck(golden)
        }
        Key.Escape -> service.view.confirmingCheck = false
        else -> Unit
    }
    return true
}

private fun handleChord(service: AtlasHostService, golden: GoldenController, event: KeyEvent): Boolean {
    if (!event.ctrl || event.alt || event.meta) return false
    if (handleZoom(service, event)) return true
    when {
        event.latin == 'k' -> service.focusSearch()
        event.latin == 'b' -> service.view.sidebarHidden = !service.view.sidebarHidden
        event.latin == 'j' -> service.view.argsHidden = !service.view.argsHidden
        event.key == Key.Enter -> {
            val selected = service.selection.value ?: return false
            service.startCheck(golden, "${selected.group.title}/${selected.entry.name}")
        }
        else -> return false
    }
    return true
}

/** Ctrl with `+`, `-`, `0` and `9` on a canvas: closer, farther, its natural size, all of it. */
private fun handleZoom(service: AtlasHostService, event: KeyEvent): Boolean {
    val view = service.canvas?.let(service::canvasView) ?: return false
    when {
        event.character == '+' || event.character == '=' -> view.zoomBy(ZOOM_STEP)
        event.character == '-' -> view.zoomBy(1 / ZOOM_STEP)
        event.latin == '0' -> view.zoomTo(1f)
        event.latin == '9' -> view.fit()
        else -> return false
    }
    return true
}

/** On the tab of the script: arrows, Home and End walk it, Space plays it. */
private fun handlePlayerKey(service: AtlasHostService, event: KeyEvent): Boolean {
    if (service.view.tab != MainTab.Script || service.selection.value == null) return false
    val player = service.view.player
    when (event.key) {
        Key.Left -> player.step(-1)
        Key.Right -> player.step(1)
        Key.Home -> player.go(0)
        Key.End -> player.go(Int.MAX_VALUE)
        Key.Space -> player.toggle()
        else -> return false
    }
    return true
}

/** How far an arrow moves a canvas, in pixels. */
private const val CANVAS_STEP = 64f

/** The arrows move a canvas that nothing else used them for. */
private fun handleCanvasKey(service: AtlasHostService, event: KeyEvent): Boolean {
    val view = service.canvas?.let(service::canvasView) ?: return false
    when (event.key) {
        Key.Left -> view.panBy(CANVAS_STEP, 0f)
        Key.Right -> view.panBy(-CANVAS_STEP, 0f)
        Key.Up -> view.panBy(0f, CANVAS_STEP)
        Key.Down -> view.panBy(0f, -CANVAS_STEP)
        else -> return false
    }
    return true
}

private fun handlePlainKey(service: AtlasHostService, event: KeyEvent): Boolean {
    if (event.ctrl || event.alt || event.meta) return false
    if (handleCanvasKey(service, event) || handlePlayerKey(service, event)) return true
    val view = service.view
    when {
        event.latin == '/' -> service.focusSearch()
        event.latin == 'm' -> view.measure(!view.measuring)
        event.key == Key.Escape && view.measuring -> view.measure(false)
        else -> return false
    }
    return true
}
