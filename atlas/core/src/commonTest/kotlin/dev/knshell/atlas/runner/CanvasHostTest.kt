package dev.knshell.atlas.runner

import dev.knshell.atlas.dsl.canvas
import dev.knshell.atlas.sampleGroup
import dev.knshell.inspect.windowInspector
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CanvasHostTest {

    private val group = sampleGroup()
    private val showcase = canvas("Showcase", category = "Look") { block("one") {} }
    private val screens = canvas("Screens") { block("two") {} }

    private fun host() = AtlasHostService(listOf(showcase, group, screens))

    @Test
    fun `a canvas and a story take each other's place`() {
        val service = host()
        service.select(group, group.entries.first())
        service.open(showcase)
        assertSame(showcase, service.canvas)
        assertNull(service.selection.value)

        service.select(group, group.entries.first())
        assertNull(service.canvas)
        assertEquals("Primary", service.selection.value?.entry?.name)
        assertEquals(listOf("Button"), service.groups.map { it.title })
        assertEquals(listOf("Showcase", "Screens"), service.canvases.map { it.title })
    }

    @Test
    fun `a canvas keeps its view and is remembered`() {
        val service = host()
        service.open(showcase)
        service.canvasView(showcase).panBy(10f, 0f)
        assertEquals(34f, service.canvasView(showcase).x)
        assertEquals(24f, service.canvasView(screens).x)

        val memory = AtlasMemory.parse(service.memory(service.selection.value).toJson())
        assertEquals("Showcase", memory.canvas)
        assertNull(memory.story)
        assertSame(showcase, resolveCanvas(service.canvases, "showcase"))
        assertNull(resolveCanvas(service.canvases, "Button/Primary"))
    }

    @Test
    fun `two canvases of one title are refused`() {
        assertFailsWith<IllegalArgumentException> { AtlasHostService(listOf(screens, canvas("screens") {})) }
    }

    @Test
    fun `the tree lists canvases above the groups of their category and the arrows reach them`() {
        val sections = sidebarSections(host().items)
        assertEquals(listOf("Look", null), sections.map { it.category })
        assertEquals(listOf("Screens"), sections[1].canvases.map { it.title })
        assertEquals(listOf("Button"), sections[1].groups.map { it.group.title })
        assertEquals(listOf("Showcase"), sidebarSections(host().items, searchWords("look")).flatMap { it.canvases }.map { it.title })
        assertTrue(sidebarSections(host().items, canvases = false).flatMap { it.canvases }.isEmpty())

        val state = SidebarState(host().items)
        state.move(1)
        assertEquals("Showcase", state.cursorKey)
        state.move(1)
        assertEquals("Screens", state.cursorKey)
        state.move(1)
        assertEquals("Button/Primary", state.cursorKey)
        state.search("screens")
        assertEquals("Screens", (state.atCursor() as SidebarTarget.Canvas).canvas.title)
    }

    @Test
    fun `the tools list open and find canvases`() {
        val service = host()
        val commands = AtlasCommands(service, windowInspector(), idle = {})
        fun call(name: String, arguments: String = "{}"): String {
            val request = """{"id":1,"method":"tools/call","params":{"name":"$name","arguments":$arguments}}"""
            return Json.parseToJsonElement(runBlocking { commands.handle(request) }).jsonObject
                .getValue("result").jsonObject.getValue("content").jsonArray.first().jsonObject
                .getValue("text").jsonPrimitive.content
        }

        assertTrue("\"kind\":\"canvas\"" in call("list_stories"))
        assertTrue("\"blocks\":[\"two\"]" in call("select_story", """{"story":"screens"}"""))
        assertSame(screens, service.canvas)
        assertTrue("no story is selected" in call("get_args"))
        assertTrue("\"Showcase\"" in call("search_stories", """{"query":"look"}"""))
    }
}
