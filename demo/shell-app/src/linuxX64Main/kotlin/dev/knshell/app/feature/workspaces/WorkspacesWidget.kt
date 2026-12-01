package dev.knshell.app.feature.workspaces

import androidx.compose.runtime.Composable
import dev.knshell.app.core.format.fillPlaceholders
import dev.knshell.app.core.format.requireKnownPlaceholders
import dev.knshell.app.core.widgets.WidgetFactory
import dev.knshell.core.WorkspaceInfo
import dev.knshell.services.ShellService
import dev.knshell.services.WorkspacesService
import dev.knshell.app.ui.Effect
import dev.knshell.app.ui.IndicatorColor
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Params of the `workspaces` widget.
 *
 * - [format]: the text of a tab, with `{label}`, `{name}` and `{id}`;
 * - [labels]: a text for some workspaces, by name, as `name:text` pairs separated by spaces
 *   (`"1:󰈹 2: 3:"`); `{label}` is the workspace's text, or its name without one;
 * - [persistent]: workspaces 1 to this number are shown even while they do not exist; a click
 *   creates one;
 * - [special]: also show special workspaces (`special:…`);
 * - [style]: `tabs` with their text, `dots`, or `pill`: dots with the active one widened into a pill
 *   with its text;
 * - [inactive]: show the workspaces that are not active as well;
 * - [dotText]: in `dots` and `pill`, draw the inactive dots larger with their text in them;
 * - [dotSize]: of a dot in `dots` and `pill`, in pixels; the active bar of `dots` grows with it;
 * - [activeEffect]: `none`, `gradient`, `glow` or `pulse` on the active one, from the primary
 *   colour to [accent];
 * - [border]: a one pixel border around the row;
 * - [width] and [activeWidth]: of a tab and of the active one, and [activeWidth] of the pill; a longer
 *   text needs more.
 */
@Serializable
data class WorkspacesParams(
    val format: String = "{label}",
    val labels: String = "",
    val persistent: Int = 0,
    val special: Boolean = false,
    val style: WorkspaceStyle = WorkspaceStyle.Tabs,
    val inactive: Boolean = true,
    @SerialName("dot-text") val dotText: Boolean = false,
    @SerialName("dot-size") val dotSize: Int = 6,
    @SerialName("active-effect") val activeEffect: Effect = Effect.None,
    val accent: IndicatorColor = IndicatorColor.Secondary,
    val border: Boolean = false,
    val width: Int = 24,
    @SerialName("active-width") val activeWidth: Int = 36,
) {
    /** The texts of [labels], by workspace name. */
    val labelsByName: Map<String, String> = labels.split(' ').filter { it.isNotEmpty() }.associate { pair ->
        val name = pair.substringBefore(':')
        require(':' in pair && name.isNotEmpty()) { "labels takes name:text pairs, got \"$pair\"" }
        name to pair.substringAfter(':')
    }

    init {
        requireKnownPlaceholders(format, WORKSPACE_PLACEHOLDERS)
        require(persistent in 0..MAX_PERSISTENT) { "persistent is 0 to $MAX_PERSISTENT, got $persistent" }
        require(width > 0 && activeWidth > 0) { "width and active-width are above 0" }
        require(dotSize in 2..24) { "dot-size is 2 to 24, got $dotSize" }
    }

    /** The text of the tab of [workspace]. */
    fun text(workspace: WorkspaceInfo): String = fillPlaceholders(format) { name ->
        when (name) {
            "label" -> labelsByName[workspace.name] ?: workspace.name
            "name" -> workspace.name
            "id" -> workspace.id.toString()
            else -> null
        }
    }
}

private const val MAX_PERSISTENT = 20

/** How the workspaces are drawn. */
@Serializable
enum class WorkspaceStyle {
    @SerialName("tabs") Tabs,
    @SerialName("dots") Dots,
    @SerialName("pill") Pill,
}

/** The placeholders of [WorkspacesParams.format]. */
val WORKSPACE_PLACEHOLDERS = listOf("label", "name", "id")

/** One tab: a workspace, and whether it exists or is only kept by `persistent`. */
data class WorkspaceTab(val workspace: WorkspaceInfo, val exists: Boolean)

/**
 * The tabs to show for [workspaces]: special ones only with [WorkspacesParams.special], inactive ones
 * only with [WorkspacesParams.inactive], the persistent ones that do not exist added, all by id,
 * special ones (negative ids) last.
 */
fun workspaceTabs(workspaces: List<WorkspaceInfo>, params: WorkspacesParams): List<WorkspaceTab> {
    if (!params.inactive) return workspaces.filter { it.active }.map { WorkspaceTab(it, exists = true) }
    val shown = workspaces.filter { params.special || !it.name.startsWith("special:") }
    val missing = (1..params.persistent)
        .filter { n -> shown.none { it.name == "$n" } }
        .map { n -> WorkspaceTab(WorkspaceInfo(id = n, name = "$n", active = false), exists = false) }
    return (shown.map { WorkspaceTab(it, exists = true) } + missing)
        .sortedWith(compareBy({ it.workspace.id < 0 }, { it.workspace.id }))
}

class WorkspacesWidget(private val service: WorkspacesService) : WidgetFactory<WorkspacesParams> {
    override val id: String = "workspaces"
    override val params: KSerializer<WorkspacesParams> = WorkspacesParams.serializer()
    override val services: List<ShellService> = listOf(service)

    @Composable
    override fun Content(params: WorkspacesParams) {
        Workspaces(service, params)
    }
}
