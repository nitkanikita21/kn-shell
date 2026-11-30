package dev.knshell.app.core.commands

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A provider whose commands echo their arguments, so the tests can see what the bus passed on. */
private class TestProvider(override val namespace: String = "test") : CommandProvider {
    override val commands: List<CommandSpec> = listOf(
        CommandSpec(name = "echo", usage = "<words…>", help = "Print the words") { args ->
            CommandResult.Ok(args.joinToString("|"))
        },
        CommandSpec(name = "boom", help = "Always fails") { throw IllegalStateException("kaput") },
    )
}

private class OtherProvider(override val namespace: String) : CommandProvider {
    override val commands: List<CommandSpec> = listOf(CommandSpec(name = "go", help = "Go") { CommandResult.Ok() })
}

class CommandBusTest {

    private val bus = CommandBus(listOf(TestProvider(), OtherProvider("bar")))

    @Test
    fun helpListsEveryCommandSortedOneLineEach() {
        assertEquals(
            listOf(
                "bar go — Go",
                "test boom — Always fails",
                "test echo <words…> — Print the words",
            ).joinToString("\n"),
            bus.help(),
        )
    }

    @Test
    fun helpCommandAnswersTheHelp() = runBlocking {
        assertEquals(CommandResult.Ok(bus.help()), bus.dispatch(listOf("help")))
    }

    @Test
    fun emptyCommandIsAnError() = runBlocking {
        assertEquals(CommandResult.Error("No command. Try: help"), bus.dispatch(emptyList()))
    }

    @Test
    fun unknownNamespaceIsAnError() = runBlocking {
        assertEquals(
            CommandResult.Error("Unknown command namespace \"nope\". Try: help"),
            bus.dispatch(listOf("nope", "x")),
        )
    }

    @Test
    fun unknownNameIsAnErrorListingTheNamespace() = runBlocking {
        assertEquals(
            CommandResult.Error("Unknown command \"test nope\". Commands of test: echo, boom"),
            bus.dispatch(listOf("test", "nope")),
        )
    }

    @Test
    fun argumentsArePassedThrough() = runBlocking {
        assertEquals(CommandResult.Ok("a|b c"), bus.dispatch(listOf("test", "echo", "a", "b c")))
    }

    @Test
    fun aThrowingHandlerBecomesAnError() = runBlocking {
        assertEquals(
            CommandResult.Error("test boom failed: kaput"),
            bus.dispatch(listOf("test", "boom")),
        )
    }

    @Test
    fun duplicateNamespaceThrows() {
        assertFailsWith<IllegalStateException> { bus.register(TestProvider("bar")) }
    }

    @Test
    fun duplicateCommandNameInOneProviderThrows() {
        val twice = object : CommandProvider {
            override val namespace = "dup"
            override val commands = listOf(
                CommandSpec(name = "x", help = "a") { CommandResult.Ok() },
                CommandSpec(name = "x", help = "b") { CommandResult.Ok() },
            )
        }
        assertFailsWith<IllegalStateException> { CommandBus(listOf(twice)) }
    }

    @Test
    fun existsChecksNamespaceAndNameOnly() {
        assertTrue(bus.exists(listOf("test", "echo")))
        assertTrue(bus.exists(listOf("test", "echo", "any", "args")))
        assertFalse(bus.exists(listOf("test", "nope")))
        assertFalse(bus.exists(listOf("nope", "echo")))
        assertFalse(bus.exists(listOf("test")))
    }

    @Test
    fun dispatchOfALineTokenizesQuotes() = runBlocking {
        assertEquals(CommandResult.Ok("a b|c"), bus.dispatch("test echo \"a b\" c"))
    }

    @Test
    fun dispatchOfABadLineIsAnError() = runBlocking {
        val result = bus.dispatch("test echo \"open")
        assertIs<CommandResult.Error>(result)
        assertEquals("Unterminated quote", result.message)
    }
}
