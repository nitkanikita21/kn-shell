package dev.knshell.app.feature.window

import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.widgets.ResolvedWidget
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.core.ActiveWindow
import dev.knshell.services.HyprlandService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class WindowParamsTest {
    private val kitty = ActiveWindow(`class_` = "kitty", title = "~/CODING/kn-shell")

    @Test
    fun theFormatTakesTheTitleAndTheClass() {
        assertEquals("~/CODING/kn-shell", WindowParams().text(kitty))
        assertEquals("kitty · ~/CODING/kn-shell", WindowParams(format = "{class} · {title}").text(kitty))
    }

    @Test
    fun aLongTextIsCutWithAnEllipsis() {
        assertEquals("~/CODING/…", WindowParams(maxLength = 10).shortText(kitty))
        assertEquals("~/CODING/kn-shell", WindowParams(maxLength = 0).shortText(kitty))
    }

    @Test
    fun withoutAWindowTheEmptyTextIsShown() {
        assertEquals("", WindowParams().text(null))
        assertEquals("Desktop", WindowParams(empty = "Desktop").text(ActiveWindow(`class_` = "", title = "")))
    }

    @Test
    fun badParamsAreRejected() {
        val registry = WidgetRegistry(listOf(WindowWidget(HyprlandService())), Json)
        fun resolve(key: String, value: JsonPrimitive) = registry.resolve(WidgetEntry("window", JsonObject(mapOf(key to value))))
        assertIs<ResolvedWidget.Error>(resolve("format", JsonPrimitive("{app}")))
        assertIs<ResolvedWidget.Error>(resolve("style", JsonPrimitive("chip")))
        assertIs<ResolvedWidget.Ok<*>>(resolve("style", JsonPrimitive("text")))
        assertIs<ResolvedWidget.Error>(resolve("color", JsonPrimitive("pink")))
        assertIs<ResolvedWidget.Ok<*>>(resolve("color", JsonPrimitive("warning")))
    }
}
