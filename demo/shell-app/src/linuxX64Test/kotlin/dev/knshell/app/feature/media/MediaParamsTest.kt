package dev.knshell.app.feature.media

import dev.knshell.app.core.config.WidgetEntry
import dev.knshell.app.core.widgets.ResolvedWidget
import dev.knshell.app.core.widgets.WidgetRegistry
import dev.knshell.core.MediaState
import dev.knshell.services.MediaService
import dev.knshell.services.SpectrumService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class MediaParamsTest {
    private fun state(artist: String = "Daft Punk", title: String = "Veridis Quo") =
        MediaState(title = title, artist = artist, playing = true, player = "spotify", available = true)

    @Test
    fun theTextComesFromTheFormat() {
        assertEquals("Daft Punk - Veridis Quo", MediaParams().text(state()))
        assertEquals("Veridis Quo (spotify)", MediaParams(format = "{title} ({player})").text(state()))
    }

    @Test
    fun aMissingArtistLeavesNoSeparator() {
        assertEquals("Veridis Quo", MediaParams().text(state(artist = "")))
    }

    @Test
    fun aLongTextIsCut() {
        assertEquals("Daft Punk - Ve…", MediaParams(maxLength = 15).text(state()))
    }

    @Test
    fun badParamsAreRejected() {
        val registry = WidgetRegistry(listOf(MediaWidget(MediaService(), SpectrumService()), CavaWidget(SpectrumService())), Json)
        fun resolve(id: String, key: String, value: JsonPrimitive) = registry.resolve(WidgetEntry(id, JsonObject(mapOf(key to value))))
        assertIs<ResolvedWidget.Error>(resolve("media", "style", JsonPrimitive("vinyl")))
        assertIs<ResolvedWidget.Error>(resolve("media", "format", JsonPrimitive("{album}")))
        assertIs<ResolvedWidget.Error>(resolve("media", "effect", JsonPrimitive("flow")))
        assertIs<ResolvedWidget.Error>(resolve("media", "style", JsonPrimitive("buttons")))
        assertIs<ResolvedWidget.Ok<*>>(resolve("media", "style", JsonPrimitive("capsule")))
        assertIs<ResolvedWidget.Error>(resolve("cava", "bars", JsonPrimitive(0)))
        assertIs<ResolvedWidget.Ok<*>>(resolve("cava", "style", JsonPrimitive("wave")))
    }
}
