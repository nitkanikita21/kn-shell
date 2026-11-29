package dev.knshell.atlas.dsl

import dev.knshell.atlas.core.arg.Arg
import dev.knshell.atlas.core.arg.ArgItem
import dev.knshell.atlas.core.arg.without
import dev.knshell.compose.Color
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ControlsBuilderTest {

    private fun described() = controls {
        docs("All of it.")
        section("Theme")
        val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
        val accent by color("Accent", Color.hex(0x2EC27E), listOf(Color.hex(0xFF0000)), hint = "The hue counts.")
        section(
            "Shape",
            """
                For every component.
            """,
        )
        val radius by int(8, 0..24, hint = "0 is square")
        docs("Scales four steps.")

        golden("Dark")
        golden("Square") {
            mode set "Light"
            radius set 0
        }
        wrap { _, story -> story() }
    }

    @Test
    fun `controls keep their order with headings and explanations`() {
        val controls = described()
        val (mode, accent, radius) = controls.args

        assertEquals(listOf("mode", "accent", "radius"), controls.args.map { it.name })
        assertEquals(listOf("Mode", "Accent", "radius"), controls.args.map { it.title })
        assertEquals(listOf(null, "The hue counts.", "0 is square"), controls.args.map { it.hint })
        assertEquals(
            listOf(
                ArgItem.Docs("All of it."),
                ArgItem.Section("Theme"),
                ArgItem.Control(mode),
                ArgItem.Control(accent),
                ArgItem.Section("Shape", "For every component."),
                ArgItem.Control(radius),
                ArgItem.Docs("Scales four steps."),
            ),
            controls.items,
        )
    }

    @Test
    fun `a golden set gives its values over the defaults`() {
        val controls = described()
        val mode = controls.args[0] as Arg.Choice<*>
        val radius = controls.args[2] as Arg.IntNum
        val (dark, square) = controls.sets

        assertEquals(listOf("Dark", "Square"), controls.sets.map { it.name })
        assertEquals("Dark", dark.values[mode])
        assertEquals(8, dark.values[radius])
        assertEquals("Light", square.values[mode])
        assertEquals(0, square.values[radius])
    }

    @Test
    fun `what cannot work is refused where it is declared`() {
        fun failure(build: ControlsBuilder.() -> Unit): String =
            assertFailsWith<Throwable> { controls(build) }.message!!
        val foreign = described().args.last() as Arg.IntNum

        assertContains(failure { }, "no wrap")
        assertContains(
            failure {
                golden("Dark")
                golden("dark")
            },
            "duplicate golden set",
        )
        assertContains(failure { golden("A") { foreign set 1 } }, "not a control here")
        assertContains(
            failure {
                val radius by int(8, 0..24)
                golden("A") { radius set 99 }
            },
            "cannot be 99",
        )
        assertContains(failure { val mode by choice(listOf("a"), "b") }, "is not one of")
        assertContains(
            failure {
                wrap { _, story -> story() }
                wrap { _, story -> story() }
            },
            "twice",
        )
    }

    @Test
    fun `a group declares the same way and what it says first is about the component`() {
        val group = group("Menu") {
            docs("A menu.")
            section("Look")
            val title by string("Title", "Menu", hint = "Shown on top")
            val open by boolean(false)
            render { _ -> }
            story("Basic")
        }

        assertEquals("A menu.", group.docs)
        assertEquals(
            listOf(ArgItem.Section("Look"), ArgItem.Control(group.args[0]), ArgItem.Control(group.args[1])),
            group.layout,
        )
        assertEquals(listOf("Title", "open"), group.args.map { it.title })
        assertNull(group("Bare") { render { _ -> }; story("Basic") }.docs)
    }

    @Test
    fun `a section that loses all its controls goes with them`() {
        val controls = described()
        val (mode, accent, radius) = controls.args

        assertEquals(
            listOf(
                ArgItem.Docs("All of it."),
                ArgItem.Section("Shape", "For every component."),
                ArgItem.Control(radius),
                ArgItem.Docs("Scales four steps."),
            ),
            controls.items.without(listOf(mode, accent)),
        )
        assertEquals(controls.items - ArgItem.Control(mode), controls.items.without(listOf(mode)))
    }
}
