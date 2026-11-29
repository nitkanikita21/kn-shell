package dev.knshell.atlas.runner

import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.dsl.controls
import dev.knshell.atlas.sampleGroup
import dev.knshell.compose.Color
import dev.knshell.inspect.windowInspector
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ControlsHostTest {

    private val controls = controls {
        val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
        val accent by color("Accent", Color.hex(0x2EC27E), listOf(Color.hex(0xFF0000)))
        val radius by int("Corners", 8, 0..24)
        golden("Dark") { mode set "Dark" }
        golden("Light") { mode set "Light" }
        wrap { _, story -> story() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> AtlasHostService.value(name: String): T =
        settings[controls!!.args.single { it.name == name } as Arg<T>]

    @Test
    fun `the panel is in the set whose values it holds`() {
        val service = AtlasHostService(listOf(sampleGroup()), controls)
        val (dark, light) = controls.sets

        assertEquals(dark, service.activeSet)
        service.apply(light)
        assertEquals(light, service.activeSet)
        assertEquals("Light", service.value("mode"))

        @Suppress("UNCHECKED_CAST")
        service.settings.set(controls.args.last() as Arg<Int>, 0)
        assertNull(service.activeSet)
        // A set puts back the defaults it does not name.
        service.apply(light)
        assertEquals(8, service.value("radius"))
    }

    @Test
    fun `the values that were changed come back next time`() {
        val first = AtlasHostService(listOf(sampleGroup()), controls)
        first.apply(controls.sets[1])
        @Suppress("UNCHECKED_CAST")
        first.settings.set(controls.args[1] as Arg<Color>, Color.hex(0x112233))

        val memory = first.memory(null)
        val second = AtlasHostService(listOf(sampleGroup()), controls)
        second.restore(AtlasMemory.parse(memory.toJson()))

        assertEquals(mapOf("mode" to "Light", "accent" to "#112233"), memory.controls)
        assertEquals("Light", second.value("mode"))
        assertEquals(Color.hex(0x112233), second.value("accent"))
        second.restore(AtlasMemory(controls = mapOf("radius" to "99", "mode" to "Gone")))
        assertEquals(8, second.value("radius"))
        assertEquals("Light", second.value("mode"))
    }

    @Test
    fun `the tools read and change the controls`() {
        val service = AtlasHostService(listOf(sampleGroup()), controls)
        val commands = AtlasCommands(service, windowInspector(), idle = {})
        fun call(name: String, arguments: String = "{}"): Pair<Boolean, String> {
            val request = """{"id":1,"method":"tools/call","params":{"name":"$name","arguments":$arguments}}"""
            val result = Json.parseToJsonElement(runBlocking { commands.handle(request) })
                .jsonObject.getValue("result").jsonObject
            val text = result.getValue("content").jsonArray.first().jsonObject.getValue("text").jsonPrimitive.content
            return (result.getValue("isError").jsonPrimitive.content == "true") to text
        }

        val listed = call("get_controls").second
        assertTrue("\"environment\":\"Dark\"" in listed, listed)
        assertTrue("\"type\":\"color\"" in listed && "\"swatches\":[\"#FF0000\"]" in listed, listed)
        assertTrue("\"title\":\"Corners\"" in listed, listed)

        val changed = call("set_controls", """{"values":{"accent":"#000000","radius":0}}""")
        assertTrue(!changed.first && "\"#000000\"" in changed.second, changed.second)
        assertEquals(0, service.value("radius"))

        // All or nothing.
        val refused = call("set_controls", """{"values":{"radius":4,"accent":"black"}}""")
        assertTrue(refused.first && "accent" in refused.second, refused.second)
        assertEquals(0, service.value("radius"))

        assertTrue(!call("set_environment", """{"name":"light"}""").first)
        assertEquals(controls.sets[1], service.activeSet)
        assertTrue(call("set_environment", """{"name":"Sepia"}""").first)
        call("reset_controls")
        assertEquals("Dark", service.value("mode"))
    }

    @Test
    fun `a catalog without controls has none to list`() {
        val service = AtlasHostService(listOf(sampleGroup()))

        assertNull(service.activeSet)
        assertEquals(emptyMap(), service.memory(null).controls)
    }
}
