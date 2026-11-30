@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.knshell.app.core.ipc

import dev.knshell.app.core.commands.CommandBus
import dev.knshell.app.core.commands.CommandProvider
import dev.knshell.app.core.commands.CommandResult
import dev.knshell.app.core.commands.CommandSpec
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.random.Random
import platform.posix.F_OK
import platform.posix.access
import platform.posix.close
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private object EchoProvider : CommandProvider {
    override val namespace = "test"
    override val commands = listOf(
        CommandSpec(name = "echo", help = "Echo the words") { args -> CommandResult.Ok(args.joinToString(" ")) },
    )
}

/** A command that takes a while, so a test can stop the server while its request is in flight. */
private class SlowProvider(private val started: CompletableDeferred<Unit>) : CommandProvider {
    override val namespace = "slow"
    override val commands = listOf(
        CommandSpec(name = "wait", help = "Answer after 200 ms") {
            started.complete(Unit)
            delay(200)
            CommandResult.Ok("late")
        },
    )
}

/** True when a file (here: the socket) exists at [path]. */
private fun fileExists(path: String): Boolean = memScoped { access(path.cstr.ptr, F_OK) == 0 }

class IpcTest {

    private val bus = CommandBus(listOf(EchoProvider))

    /** A fresh socket path per test: the tests run in one process and must not share a socket. */
    private fun newPath() = "/tmp/kn-ipc-test-${Random.nextInt(1, Int.MAX_VALUE)}.sock"

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Waits until a server answers on [path], for up to 2 s. */
    private suspend fun awaitAlive(path: String) {
        withTimeout(2_000) {
            while (!isServerAlive(path)) delay(20)
        }
    }

    @Test
    fun commandIsRunAndItsOutputComesBack() = runBlocking {
        val path = newPath()
        val scope = newScope()
        val server = UnixIpcServer(path, scope, bus)
        try {
            server.start()
            awaitAlive(path)

            assertEquals(IpcReply(true, "a b"), send(path, listOf("test", "echo", "a b")))
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test
    fun unknownCommandIsNotOk() = runBlocking {
        val path = newPath()
        val scope = newScope()
        val server = UnixIpcServer(path, scope, bus)
        try {
            server.start()
            awaitAlive(path)

            val reply = send(path, listOf("test", "nope"))
            assertFalse(reply.ok)
            assertEquals("Unknown command \"test nope\". Commands of test: echo", reply.text)
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test
    fun malformedRequestGetsABadRequestReply() = runBlocking {
        val path = newPath()
        val scope = newScope()
        val server = UnixIpcServer(path, scope, bus)
        try {
            server.start()
            awaitAlive(path)

            val fd = connectUnixSocket(path)
            assertTrue(fd >= 0)
            writeAll(fd, "{not an array}\n".encodeToByteArray())
            val line = readRequestLine(fd, MAX_LINE_BYTES)
            close(fd)
            assertTrue(line!!.startsWith("{\"ok\":false,\"error\":\"Bad request: "), line)
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test
    fun aliveWhileRunning() = runBlocking {
        val path = newPath()
        val scope = newScope()
        val server = UnixIpcServer(path, scope, bus)
        try {
            assertFalse(isServerAlive(path))
            server.start()
            awaitAlive(path)
            assertTrue(isServerAlive(path))
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test
    fun aSecondServerDoesNotStealTheSocket() = runBlocking {
        val path = newPath()
        val firstScope = newScope()
        val secondScope = newScope()
        val first = UnixIpcServer(path, firstScope, bus)
        val second = UnixIpcServer(path, secondScope, bus)
        try {
            first.start()
            awaitAlive(path)

            second.start()
            delay(300) // give the second server time to find the path taken and give up
            assertEquals(IpcReply(true, "still first"), send(path, listOf("test", "echo", "still", "first")))

            second.stop() // must not remove the socket that the first server owns
            assertTrue(isServerAlive(path))
            assertEquals(IpcReply(true, "x"), send(path, listOf("test", "echo", "x")))
        } finally {
            second.stop()
            first.stop()
            firstScope.cancel()
            secondScope.cancel()
        }
    }

    @Test
    fun afterStopNothingAnswers() = runBlocking {
        val path = newPath()
        val scope = newScope()
        val server = UnixIpcServer(path, scope, bus)
        try {
            server.start()
            awaitAlive(path)
            server.stop()
            scope.cancel()

            assertFalse(isServerAlive(path))
            val reply = send(path, listOf("test", "echo", "x"))
            assertFalse(reply.ok)
            assertTrue(reply.text.startsWith("kn-shell is not running"), reply.text)
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test
    fun stopLetsTheRequestInFlightGetItsReplyAndRemovesTheSocket() = runBlocking {
        val path = newPath()
        val scope = newScope()
        val started = CompletableDeferred<Unit>()
        val server = UnixIpcServer(path, scope, CommandBus(listOf(EchoProvider, SlowProvider(started))))
        try {
            server.start()
            awaitAlive(path)
            assertTrue(fileExists(path))

            val reply = async(Dispatchers.Default) { send(path, listOf("slow", "wait")) }
            withTimeout(2_000) { started.await() } // the request has been read and its handler is running
            server.stop()

            assertEquals(IpcReply(true, "late"), reply.await())
            assertFalse(fileExists(path))
            assertFalse(isServerAlive(path))
            server.stop() // a second stop does nothing
        } finally {
            server.stop()
            scope.cancel()
        }
    }
}
