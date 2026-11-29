// ---------------------------------------------------------------------------
// What a golden run found, as data and as `report.json`: the run writes it after every case, the
// atlas window reads it to show the differences.
// ---------------------------------------------------------------------------

package dev.knshell.atlas.runner.golden

import kotlinx.serialization.json.long
import dev.knshell.atlas.play.PlayStep
import dev.knshell.inspect.NodeBounds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

enum class CaseStatus {
    Same,
    Changed,

    /** There is no golden yet. */
    New,

    /** The story could not be rendered. */
    Error,

    /** The story's `play` script failed. */
    PlayFailed,

    /** A golden that no story produces. */
    Orphan,
}

/** One picture of a frame: [path] relative to the output directory, [bounds] relative to the story. */
data class FrameLayer(val path: String, val bounds: NodeBounds)

/**
 * The story at the moment [moment] of its script: the story itself first, then its open popups.
 * [target] is the widget the moment is about, relative to the story like the layers.
 */
data class PlayFrame(val moment: Int, val layers: List<FrameLayer>, val target: NodeBounds? = null)

/** The picture a run took last, relative to its output directory: what a watcher can show. */
data class LatestShot(val path: String, val id: String, val story: String, val width: Int, val height: Int)

data class CaseResult(
    val id: String,
    val story: String,
    /** Golden file, relative to the golden directory. */
    val path: String,
    val status: CaseStatus,
    val differingPixels: Int = 0,
    /** Size of the new picture, 0 when there is none. */
    val width: Int = 0,
    val height: Int = 0,
    /** Size of the golden it was compared with, 0 when there is none. */
    val expectedWidth: Int = 0,
    val expectedHeight: Int = 0,
    val error: String? = null,
    /** What the `play` script of the story did, on the case of its first picture. */
    val steps: List<PlayStep> = emptyList(),
    /** When the case was checked, in seconds since the epoch; 0 when not known. */
    val checkedAt: Long = 0,
    /** From a check of an earlier build, kept beside newer results: shown, never accepted. */
    val stale: Boolean = false,
    /** How the story looked at the moments of its script, beside [steps]. */
    val frames: List<PlayFrame> = emptyList(),
) {
    private val stem: String get() = path.removeSuffix(".png")

    /** The pictures of a differing case, relative to the output directory. */
    val expectedFile: String get() = "$stem.expected.png"
    val actualFile: String get() = "$stem.actual.png"
    val diffFile: String get() = "$stem.diff.png"
}

/** What drew the pictures: see `Inspector.renderEnvironment`. */
data class RenderEnvironment(val values: List<Pair<String, String>>) {
    /** The content of `environment.txt`. */
    fun toText(): String = values.joinToString("") { (key, value) -> "$key $value\n" }

    /** What changed from this one to [other], one `key: old → new` per difference. */
    fun differencesTo(other: RenderEnvironment): List<String> {
        val mine = values.toMap()
        val theirs = other.values.toMap()
        return (mine.keys + theirs.keys).distinct()
            .filter { mine[it] != theirs[it] }
            .map { "$it: ${mine[it] ?: "?"} → ${theirs[it] ?: "?"}" }
    }

    /**
     * The pixels a picture drawn here has for each logical pixel of its story; 1 where nothing is
     * said, as the environments of such pictures never did.
     */
    val density: Int get() = values.firstOrNull { it.first == SCALE_KEY }?.second?.toIntOrNull() ?: 1

    companion object {
        const val SCALE_KEY = "scale"

        fun parse(text: String): RenderEnvironment = RenderEnvironment(
            text.lines().filter { ' ' in it }.map { it.substringBefore(' ') to it.substringAfter(' ') },
        )
    }
}

data class GoldenReport(
    val goldens: String,
    val output: String,
    val record: Boolean,
    /** [fileStamp] of the atlas binary that made the pictures. */
    val binary: String,
    /** What drew this run; `null` until the first picture. */
    val environment: RenderEnvironment?,
    /** What drew the goldens; `null` when none were recorded. */
    val recorded: RenderEnvironment?,
    /** Cases the run set out to render. */
    val total: Int,
    val finished: Boolean,
    val cases: List<CaseResult>,
    /** Why the run did not do what was asked, if it did not. */
    val message: String? = null,
    /** The last picture taken, while the run goes on; `null` once it is over. */
    val latest: LatestShot? = null,
    /** How long the latest run of the whole catalog took; 0 when not known. */
    val seconds: Long = 0,
) {
    /** The pixels of the pictures for each logical one, see [RenderEnvironment.density]. */
    val density: Int get() = environment?.density ?: 1

    val environmentDiffers: Boolean
        get() = environment != null && recorded != null && environment != recorded

    fun count(status: CaseStatus): Int = cases.count { it.status == status }

    fun toJson(): String = Json.encodeToString(
        JsonElement.serializer(),
        buildJsonObject {
            put("goldens", goldens)
            put("output", output)
            put("record", record)
            put("binary", binary)
            environment?.let { put("environment", it.toText()) }
            recorded?.let { put("recorded", it.toText()) }
            put("total", total)
            put("finished", finished)
            message?.let { put("message", it) }
            if (seconds != 0L) put("seconds", seconds)
            latest?.let { shot ->
                put(
                    "latest",
                    buildJsonObject {
                        put("path", shot.path)
                        put("id", shot.id)
                        put("story", shot.story)
                        put("width", shot.width)
                        put("height", shot.height)
                    },
                )
            }
            putJsonArray("cases") {
                cases.forEach { case ->
                    add(
                        buildJsonObject {
                            put("id", case.id)
                            put("story", case.story)
                            put("path", case.path)
                            put("status", case.status.name)
                            put("differingPixels", case.differingPixels)
                            put("width", case.width)
                            put("height", case.height)
                            put("expectedWidth", case.expectedWidth)
                            put("expectedHeight", case.expectedHeight)
                            case.error?.let { put("error", it) }
                            if (case.checkedAt != 0L) put("checkedAt", case.checkedAt)
                            if (case.stale) put("stale", true)
                            if (case.frames.isNotEmpty()) {
                                putJsonArray("frames") { case.frames.forEach { add(it.toJson()) } }
                            }
                            if (case.steps.isNotEmpty()) {
                                putJsonArray("steps") {
                                    case.steps.forEach { step ->
                                        add(
                                            buildJsonObject {
                                                put("text", step.text)
                                                step.error?.let { put("error", it) }
                                                step.snapshot?.let { put("snapshot", it) }
                                                if (step.action) put("action", true)
                                                step.target?.let { put("target", it) }
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }
        },
    )

    private fun PlayFrame.toJson(): JsonObject = buildJsonObject {
        put("moment", moment)
        putJsonArray("layers") {
            layers.forEach { layer ->
                add(
                    buildJsonObject {
                        put("path", layer.path)
                        putBounds(layer.bounds)
                    },
                )
            }
        }
        target?.let { put("target", buildJsonObject { putBounds(it) }) }
    }

    private fun JsonObjectBuilder.putBounds(bounds: NodeBounds) {
        put("x", bounds.x)
        put("y", bounds.y)
        put("width", bounds.width)
        put("height", bounds.height)
    }

    companion object {
        /** The report in [text], or `null` when it is not one. */
        fun parse(text: String): GoldenReport? = try {
            val json = Json.parseToJsonElement(text).jsonObject
            GoldenReport(
                goldens = json.string("goldens")!!,
                output = json.string("output")!!,
                record = json.getValue("record").jsonPrimitive.boolean,
                binary = json.string("binary")!!,
                environment = json.string("environment")?.let(RenderEnvironment::parse),
                recorded = json.string("recorded")?.let(RenderEnvironment::parse),
                total = json.int("total"),
                finished = json.getValue("finished").jsonPrimitive.boolean,
                message = json.string("message"),
                seconds = json["seconds"]?.jsonPrimitive?.long ?: 0,
                latest = (json["latest"] as? JsonObject)?.let { shot ->
                    LatestShot(
                        shot.string("path")!!,
                        shot.string("id")!!,
                        shot.string("story")!!,
                        shot.int("width"),
                        shot.int("height"),
                    )
                },
                cases = (json.getValue("cases") as JsonArray).jsonArray.map { element ->
                    val case = element.jsonObject
                    CaseResult(
                        id = case.string("id")!!,
                        story = case.string("story")!!,
                        path = case.string("path")!!,
                        status = CaseStatus.valueOf(case.string("status")!!),
                        differingPixels = case.int("differingPixels"),
                        width = case.int("width"),
                        height = case.int("height"),
                        expectedWidth = case.int("expectedWidth"),
                        expectedHeight = case.int("expectedHeight"),
                        error = case.string("error"),
                        steps = (case["steps"] as? JsonArray)?.map { item ->
                            val step = item.jsonObject
                            PlayStep(
                                text = step.string("text")!!,
                                error = step.string("error"),
                                snapshot = step.string("snapshot"),
                                action = step["action"]?.jsonPrimitive?.boolean == true,
                                target = step.string("target"),
                            )
                        }.orEmpty(),
                        frames = (case["frames"] as? JsonArray)?.map { frame(it.jsonObject) }.orEmpty(),
                        checkedAt = case["checkedAt"]?.jsonPrimitive?.long ?: 0,
                        stale = case["stale"]?.jsonPrimitive?.boolean == true,
                    )
                },
            )
        } catch (e: Exception) {
            null
        }

        private fun frame(json: JsonObject) = PlayFrame(
            moment = json.int("moment"),
            layers = json.getValue("layers").jsonArray.map { item ->
                val layer = item.jsonObject
                FrameLayer(layer.string("path")!!, bounds(layer))
            },
            target = (json["target"] as? JsonObject)?.let { bounds(it) },
        )

        private fun bounds(json: JsonObject) =
            NodeBounds(json.int("x"), json.int("y"), json.int("width"), json.int("height"))

        private fun JsonObject.string(key: String): String? = get(key)?.jsonPrimitive?.content

        private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int
    }
}
