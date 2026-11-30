package dev.knshell.app.core.widgets

import androidx.compose.runtime.Composable
import dev.knshell.app.core.config.WidgetEntry
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

@Serializable
data class FakeParams(val size: Int = 1, val label: String = "default")

class FakeFactory(override val id: String = "fake") : WidgetFactory<FakeParams> {
    override val params: KSerializer<FakeParams> = FakeParams.serializer()

    @Composable
    override fun Content(params: FakeParams) {}
}

class WidgetRegistryTest {

    private val registry = WidgetRegistry(listOf(FakeFactory()), Json)

    private fun entry(id: String, params: JsonObject) = WidgetEntry(id, params)

    @Test
    fun unknownIdIsAnError() {
        val resolved = registry.resolve(WidgetEntry("nope"))
        assertIs<ResolvedWidget.Error>(resolved)
        assertEquals("nope", resolved.widgetId)
        assertEquals("Unknown widget \"nope\"", resolved.message)
    }

    @Test
    fun badParamTypeIsAnError() {
        val resolved = registry.resolve(entry("fake", buildJsonObject { put("size", "abc") }))
        assertIs<ResolvedWidget.Error>(resolved)
        assertEquals("fake", resolved.widgetId)
    }

    @Test
    fun unknownParamKeyIsAnError() {
        val resolved = registry.resolve(entry("fake", buildJsonObject { put("sise", 2) }))
        assertIs<ResolvedWidget.Error>(resolved)
        assertEquals("fake", resolved.widgetId)
    }

    @Test
    fun missingParamsTakeTheDefaults() {
        val resolved = registry.resolve(WidgetEntry("fake"))
        assertIs<ResolvedWidget.Ok<*>>(resolved)
        assertEquals(FakeParams(), resolved.params)
    }

    @Test
    fun goodParamsAreDecoded() {
        val resolved = registry.resolve(entry("fake", buildJsonObject { put("size", 7); put("label", "bar") }))
        assertIs<ResolvedWidget.Ok<*>>(resolved)
        assertEquals(FakeParams(size = 7, label = "bar"), resolved.params)
    }

    @Test
    fun duplicateIdsThrow() {
        val error = assertFailsWith<IllegalStateException> {
            WidgetRegistry(listOf(FakeFactory(), FakeFactory()), Json)
        }
        assertEquals("Duplicate widget id: fake", error.message)
    }
}
