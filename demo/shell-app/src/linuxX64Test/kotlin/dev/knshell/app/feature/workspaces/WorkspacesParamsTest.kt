package dev.knshell.app.feature.workspaces

import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.widgets.ResolvedWidget
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.core.WorkspaceInfo
import dev.knshell.services.WorkspacesService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class WorkspacesParamsTest {
    private val open = listOf(
        WorkspaceInfo(3, "3", false),
        WorkspaceInfo(-98, "special:magic", false),
        WorkspaceInfo(1, "1", true),
    )

    private fun names(tabs: List<WorkspaceTab>) = tabs.map { it.workspace.name + if (it.exists) "" else "?" }

    @Test
    fun specialWorkspacesAreHiddenUnlessAskedFor() {
        assertEquals(listOf("1", "3"), names(workspaceTabs(open, WorkspacesParams())))
        assertEquals(listOf("1", "3", "special:magic"), names(workspaceTabs(open, WorkspacesParams(special = true))))
    }

    @Test
    fun persistentWorkspacesFillTheGaps() {
        assertEquals(listOf("1", "2?", "3", "4?"), names(workspaceTabs(open, WorkspacesParams(persistent = 4))))
    }

    @Test
    fun withoutInactiveOnlyTheActiveOneIsShown() {
        assertEquals(listOf("1"), names(workspaceTabs(open, WorkspacesParams(inactive = false, persistent = 4))))
    }

    @Test
    fun theTextComesFromTheFormatAndTheLabels() {
        val params = WorkspacesParams(format = "{id}:{label}", labels = "1:web 3:code")
        assertEquals(listOf("1:web", "3:code", "2:2"), listOf(open[2], open[0], WorkspaceInfo(2, "2", false)).map(params::text))
    }

    @Test
    fun badParamsAreRejected() {
        val registry = WidgetRegistry(listOf(WorkspacesWidget(WorkspacesService())), Json)
        fun resolve(key: String, value: JsonPrimitive) = registry.resolve(WidgetEntry("workspaces", JsonObject(mapOf(key to value))))
        assertIs<ResolvedWidget.Error>(resolve("labels", JsonPrimitive("web")))
        assertIs<ResolvedWidget.Error>(resolve("format", JsonPrimitive("{icon}")))
        assertIs<ResolvedWidget.Error>(resolve("persistent", JsonPrimitive(99)))
        assertIs<ResolvedWidget.Error>(resolve("style", JsonPrimitive("bubbles")))
        assertIs<ResolvedWidget.Error>(resolve("dot-size", JsonPrimitive(40)))
        assertIs<ResolvedWidget.Ok<*>>(resolve("style", JsonPrimitive("pill")))
        assertIs<ResolvedWidget.Ok<*>>(resolve("active-width", JsonPrimitive(48)))
    }
}

class DotShapeTest {
    @Test
    fun theActiveDotIsABarInDotsAndAPillWithTextInPill() {
        assertEquals(DotShape(16, 6, text = false), dotShape(active = true, WorkspacesParams(style = WorkspaceStyle.Dots)))
        assertEquals(DotShape(36, 18, text = true), dotShape(active = true, WorkspacesParams(style = WorkspaceStyle.Pill)))
    }

    @Test
    fun inactiveDotsFollowDotSizeOrShowTheirText() {
        assertEquals(DotShape(8, 8, text = false), dotShape(active = false, WorkspacesParams(style = WorkspaceStyle.Pill, dotSize = 8)))
        assertEquals(DotShape(18, 18, text = true), dotShape(active = false, WorkspacesParams(style = WorkspaceStyle.Pill, dotText = true)))
    }
}
