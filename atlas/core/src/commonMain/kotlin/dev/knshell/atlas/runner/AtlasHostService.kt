package dev.knshell.atlas.runner

import dev.knshell.atlas.runner.golden.goldenCases
import dev.knshell.atlas.runner.golden.GoldenController
import dev.knshell.atlas.runner.golden.CaseStatus
import dev.knshell.atlas.runner.golden.CaseResult
import dev.knshell.atlas.core.arg.parse
import dev.knshell.atlas.core.arg.format
import dev.knshell.atlas.core.arg.ArgValues
import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.GoldenSet
import dev.knshell.atlas.core.AtlasControls
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import dev.knshell.atlas.core.CatalogItem
import dev.knshell.atlas.core.StoryCanvas
import dev.knshell.atlas.core.StoryGroup
import dev.knshell.compose.PanZoomState
import dev.knshell.atlas.core.entry.MatrixView
import dev.knshell.atlas.core.entry.Variants
import dev.knshell.atlas.core.arg.LiveArgs
import dev.knshell.atlas.core.entry.StoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a canvas is first shown: a little off the corner, at its natural size. */
private const val CANVAS_MARGIN = 24f

class AtlasHostService(
    /** The catalog as the sidebar lists it. */
    val items: List<CatalogItem>,
    /** The controls of the surroundings, if the catalog describes any. */
    val controls: AtlasControls? = null,
) {
    val groups: List<StoryGroup> = items.filterIsInstance<StoryGroup>()
    val canvases: List<StoryCanvas> = items.filterIsInstance<StoryCanvas>()

    init {
        val twice = canvases.groupBy { it.title.lowercase() }.values.firstOrNull { it.size > 1 }
        require(twice == null) { "two canvases are titled \"${twice?.first()?.title}\"" }
    }

    val sidebar = SidebarState(items)

    /** How many pictures a check of everything takes at the least: every story and cell in every set. */
    val caseCount: Int by lazy {
        groups.sumOf { group -> group.entries.sumOf { if (it is Variants) it.combos.size else 1 } } *
            (controls?.sets?.size ?: 0).coerceAtLeast(1)
    }

    val view = ViewState()

    /** The values of the [controls] as the panel holds them: one set for the whole atlas. */
    val settings = LiveArgs(controls?.args.orEmpty())

    /** The golden set whose values the panel holds right now; `null` for values of one's own. */
    val activeSet: GoldenSet?
        get() = controls?.let { described ->
            described.sets.firstOrNull { set -> described.args.all { valueOf(set.values, it) == valueOf(settings, it) } }
        }

    private fun valueOf(values: ArgValues, arg: Arg<*>): Any? = values[arg]

    /** Puts the panel to the values of [set]: its own over the defaults. */
    fun apply(set: GoldenSet) {
        settings.reset()
        controls?.args?.forEach { arg -> copy(arg, set.values) }
    }

    private fun <T> copy(arg: Arg<T>, from: ArgValues) = settings.set(arg, from[arg])

    /** The values that differ from the defaults, as text by control name. */
    private fun changedSettings(): Map<String, String> = controls?.args.orEmpty().mapNotNull { arg -> changed(arg) }.toMap()

    private fun <T> changed(arg: Arg<T>): Pair<String, String>? =
        settings[arg].takeIf { it != arg.default }?.let { arg.name to arg.format(it) }

    private fun <T> restoreSetting(arg: Arg<T>, text: String) {
        arg.parse(text)?.let { settings.set(arg, it) }
    }

    private val _selection = MutableStateFlow<Selection?>(null)
    val selection: StateFlow<Selection?> = _selection.asStateFlow()

    /** The canvas on show instead of a story; no story is selected while there is one. */
    var canvas by mutableStateOf<StoryCanvas?>(null)
        private set

    // where each canvas was left, until the atlas closes
    private val canvasViews = mutableMapOf<StoryCanvas, PanZoomState>()

    fun canvasView(canvas: StoryCanvas): PanZoomState =
        canvasViews.getOrPut(canvas) { PanZoomState(CANVAS_MARGIN, CANVAS_MARGIN) }

    /** Checks everything, or what [filter] names, and shows the screen of the check. */
    fun startCheck(golden: GoldenController, filter: String? = null) {
        if (golden.running) return
        golden.check(filter)
        // A check that could not start says why where it was asked for.
        view.showCheck = golden.running
    }

    /**
     * Runs the script of [entry] paced, so that it can be watched: of the case [case], or of its first
     * one in the golden set the panel is in.
     */
    fun runLive(golden: GoldenController, group: StoryGroup, entry: StoryEntry, case: String? = null) {
        val story = "${group.title}/${entry.name}"
        val set = activeSet ?: controls?.sets?.firstOrNull()
        val chosen = case ?: goldenCases(listOf(group), story, listOfNotNull(set)).first().id
        golden.runLive(story, chosen)
    }

    /** Opens the story of a differing [case] where its difference is. */
    fun openDifference(case: CaseResult) {
        val found = resolveStory(groups, case.story) ?: return
        select(found.group, found.entry)
        view.tab = if (case.status == CaseStatus.PlayFailed) MainTab.Script else MainTab.Diff
    }

    fun open(canvas: StoryCanvas) {
        view.showCheck = false
        view.pointer = null
        _selection.value = null
        this.canvas = canvas
    }

    // живі значення args памʼятаються окремо для кожної story до закриття атласу
    private val argsByEntry = mutableMapOf<StoryEntry, LiveArgs>()

    // вигляд кожної матриці та згорнуті групи — теж до закриття атласу
    private val viewByEntry = mutableStateMapOf<Variants, MatrixView>()
    private val collapsed = mutableStateMapOf<Pair<Variants, String>, Boolean>()

    fun viewOf(entry: Variants): MatrixView = viewByEntry[entry] ?: entry.defaultView

    fun setView(entry: Variants, view: MatrixView) {
        require(view in entry.views) { "\"${entry.name}\" has no ${view.title} view" }
        viewByEntry[entry] = view
    }

    fun isCollapsed(entry: Variants, group: String): Boolean = collapsed[entry to group] == true

    fun toggleGroup(entry: Variants, group: String) {
        collapsed[entry to group] = !isCollapsed(entry, group)
    }

    fun focusSearch() {
        view.sidebarHidden = false
        sidebar.searchFocus.requestFocus()
    }

    /** What to bring back next time, with [selected] open. */
    fun memory(selected: Selection?): AtlasMemory = AtlasMemory(
        story = selected?.let { "${it.group.title}/${it.entry.name}" },
        canvas = canvas?.title,
        controls = changedSettings(),
        views = matrices().filter { viewByEntry[it.second] != null }
            .associate { (name, matrix) -> name to viewOf(matrix).name },
        closedGroups = sidebar.closedGroups,
        closedCells = matrices().flatMap { (name, matrix) ->
            collapsed.filter { it.key.first === matrix && it.value }.map { "$name/${it.key.second}" }
        }.sorted(),
        sidebarHidden = view.sidebarHidden,
        argsHidden = view.argsHidden,
        width = view.width,
        canvasBackground = view.canvasBackground.takeIf { it != CanvasBackground.Dots }?.name,
    )

    /** Puts [memory] back; what the catalog no longer has is skipped. The selection is the caller's. */
    fun restore(memory: AtlasMemory) {
        controls?.args?.forEach { arg -> memory.controls[arg.name]?.let { restoreSetting(arg, it) } }
        matrices().forEach { (name, matrix) ->
            val kept = matrix.views.firstOrNull { it.name == memory.views[name] }
            if (kept != null) viewByEntry[matrix] = kept
            memory.closedCells.filter { it.startsWith("$name/") }
                .forEach { collapsed[matrix to it.removePrefix("$name/")] = true }
        }
        sidebar.close(memory.closedGroups)
        view.sidebarHidden = memory.sidebarHidden
        view.argsHidden = memory.argsHidden
        view.width = memory.width?.takeIf { it in PREVIEW_WIDTHS }
        CanvasBackground.entries.firstOrNull { it.name == memory.canvasBackground }?.let { view.canvasBackground = it }
    }

    private fun matrices(): List<Pair<String, Variants>> = groups.flatMap { group ->
        group.entries.filterIsInstance<Variants>().map { "${group.title}/${it.name}" to it }
    }

    fun select(group: StoryGroup, entry: StoryEntry) {
        view.showCheck = false
        view.pointer = null
        if (_selection.value?.entry !== entry) view.player.reset()
        canvas = null
        _selection.value = Selection(group, entry)
    }

    fun argsFor(selection: Selection): LiveArgs =
        argsByEntry.getOrPut(selection.entry) { LiveArgs(selection.group.args) }
}
