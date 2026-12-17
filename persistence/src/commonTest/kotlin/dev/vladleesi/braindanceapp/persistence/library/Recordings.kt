// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.persistence.readTextFile
import dev.vladleesi.braindanceapp.persistence.recordingsDirectory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.math.absoluteValue
import kotlin.time.Instant

/*
 * Recorded answers of the library API to the sync requests, as the API's maintainers recorded them with synthetic
 * data. A scenario is a list of requests with the time each is made at and the answer the real server gave. The tests
 * replay the requests against `FakeSyncBackend` and require the same answers, so the fake is checked against the
 * server and not against someone's reading of it.
 *
 * Both sides write answers in one normal form. An error body is its code only. Only `ETag` (as `<etag:n>`) and
 * `Retry-After` are kept. A cursor is `<cursor:n>` by first appearance in the scenario. An instant is the offset from
 * the scenario's start as `PT<seconds>S`, and `updated_at` is `"<instant>"`, whose shape is all anybody reads.
 * The feed's
 * `games` are the sorted ids.
 */

internal const val RECORDING_GROUPS_FORMAT = 1
internal val RECORDING_GROUP_FILES =
    listOf("sync-entry", "sync-list", "sync-item", "sync-batch", "feed", "overview")

@Suppress("LongParameterList")
internal class RecordedRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val contentType: String?,
    val body: JsonElement?,
    val bodySummary: RecordedBodySummary?,
)

/** A body too long to store: [changes] smallest changes, padded with spaces to [bytes]. */
internal class RecordedBodySummary(
    val changes: Int,
    val bytes: Int,
) {
    fun text(): String {
        val head =
            (0 until changes).joinToString(",", """{"changes":[""") {
                """{"igdb_game_id":${1L + it},"modified_at":"2026-12-01T00:00:00Z","fields":{"status":"backlog"}}"""
            }
        val natural = "$head]}"
        return if (natural.length >= bytes) natural else "$head${" ".repeat(bytes - natural.length)}]}"
    }
}

internal class RecordedAnswer(
    val status: Int,
    val headers: Map<String, String>,
    val body: JsonElement?,
)

@Suppress("LongParameterList")
internal class RecordedStep(
    val atMillis: Long,
    val igdbUp: Boolean,
    val scripted: Boolean,
    val anonymous: Boolean,
    val request: RecordedRequest,
    val answer: RecordedAnswer,
)

@Suppress("LongParameterList")
internal class RecordedScenario(
    val id: String,
    val title: String,
    val cells: List<String>,
    val limits: LibraryLimits,
    val tombstones: Int,
    val unknownGames: Set<Long>,
    val steps: List<RecordedStep>,
)

private val recordingJson = Json

/** Every scenario of every group, in the files' order. */
internal fun loadRecordings(): List<RecordedScenario> =
    RECORDING_GROUP_FILES.flatMap { group ->
        val file = readTextFile("${recordingsDirectory()}/$group.json")
        val root = recordingJson.parseToJsonElement(file).jsonObject
        check(root.getValue("format").jsonPrimitive.int == RECORDING_GROUPS_FORMAT) { "$group: unknown format" }
        root.getValue("scenarios").jsonArray.map { scenarioOf(it.jsonObject) }
    }

private fun scenarioOf(json: JsonObject): RecordedScenario {
    val env = json.getValue("env").jsonObject
    val limits = env.getValue("limits").jsonObject
    return RecordedScenario(
        id = json.getValue("id").jsonPrimitive.content,
        title = json.getValue("title").jsonPrimitive.content,
        cells = json.getValue("cells").jsonArray.map { it.jsonPrimitive.content },
        limits =
            LibraryLimits(
                games = limits.getValue("games").jsonPrimitive.int,
                lists = limits.getValue("lists").jsonPrimitive.int,
                gamesPerList = limits.getValue("games_per_list").jsonPrimitive.int,
                listGamesTotal = limits.getValue("list_games_total").jsonPrimitive.int,
            ),
        tombstones = limits.getValue("tombstones").jsonPrimitive.int,
        unknownGames =
            env
                .getValue("unknown_games")
                .jsonArray
                .map { it.jsonPrimitive.long }
                .toSet(),
        steps = json.getValue("steps").jsonArray.map { stepOf(it.jsonObject) },
    )
}

private fun stepOf(json: JsonObject): RecordedStep {
    val request = json.getValue("request").jsonObject
    val answer = json.getValue("response").jsonObject
    return RecordedStep(
        atMillis = checkNotNull(parseOffset(json.getValue("at").jsonPrimitive.content)),
        igdbUp = json.getValue("igdb").jsonPrimitive.content == "up",
        scripted =
            json
                .getValue("scripted")
                .jsonPrimitive.content
                .toBoolean(),
        anonymous = json["anonymous"]?.jsonPrimitive?.content?.toBoolean() ?: false,
        request =
            RecordedRequest(
                method = request.getValue("method").jsonPrimitive.content,
                path = request.getValue("path").jsonPrimitive.content,
                query = request.getValue("query").jsonObject.mapValues { it.value.jsonPrimitive.content },
                headers = request["headers"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty(),
                contentType = request["content_type"]?.jsonPrimitive?.content,
                body = request["body"],
                bodySummary =
                    request["body_summary"]?.jsonObject?.let {
                        RecordedBodySummary(
                            it.getValue("changes").jsonPrimitive.int,
                            it.getValue("bytes").jsonPrimitive.int,
                        )
                    },
            ),
        answer =
            RecordedAnswer(
                status = answer.getValue("status").jsonPrimitive.int,
                headers = answer.getValue("headers").jsonObject.mapValues { it.value.jsonPrimitive.content },
                body = answer["body"],
            ),
    )
}

private const val MILLIS_PER_SECOND = 1000L
private const val MILLIS_DIGITS = 3
private val OFFSET = Regex("(-?)PT(\\d+)(?:\\.(\\d{1,3}))?S")
private val CURSOR_PLACEHOLDER = Regex("<cursor:\\d+>")
private val ETAG_PLACEHOLDER = Regex("<etag:\\d+>")
private val INSTANT_KEYS = setOf("modified_at", "added_at", "created_at")

internal fun offsetText(millis: Long): String {
    val whole = millis.absoluteValue / MILLIS_PER_SECOND
    val fraction =
        (millis.absoluteValue % MILLIS_PER_SECOND)
            .takeIf { it != 0L }
            ?.let { "." + it.toString().padStart(MILLIS_DIGITS, '0').trimEnd('0') }
            .orEmpty()
    return "${if (millis < 0) "-" else ""}PT$whole${fraction}S"
}

internal fun parseOffset(text: String): Long? =
    OFFSET.matchEntire(text)?.let { match ->
        val (sign, whole, fraction) = match.destructured
        val millis = whole.toLong() * MILLIS_PER_SECOND + fraction.padEnd(MILLIS_DIGITS, '0').ifEmpty { "0" }.toLong()
        if (sign == "-") -millis else millis
    }

/** Turns what the fake said into the normal form, and the recorded placeholders in a request into what it said. */
internal class AnswerNormalizer(
    private val baseMillis: Long,
) {
    private val cursors = LinkedHashMap<String, String>()
    private val etags = LinkedHashMap<String, String>()

    fun etag(real: String): String =
        if (ETAG_PLACEHOLDER.matches(real)) {
            real
        } else {
            etags.getOrPut(real) {
                "<etag:${etags.size + 1}>"
            }
        }

    /** The real text behind a placeholder from a recorded request, or the text itself. */
    fun real(text: String): String =
        cursors.entries.firstOrNull { it.value == text }?.key ?: etags.entries.firstOrNull { it.value == text }?.key
            ?: text

    fun body(element: JsonElement): JsonElement = normalize(element, null)

    /** A recorded request's `modified_at` offsets as the instants a device would send. */
    fun denormalize(
        element: JsonElement,
        key: String? = null,
    ): JsonElement =
        when (element) {
            is JsonObject -> JsonObject(element.mapValues { (name, value) -> denormalize(value, name) })
            is JsonArray -> JsonArray(element.map { denormalize(it, key) })
            is JsonNull -> element
            is JsonPrimitive ->
                if (key == "modified_at" && element.isString) {
                    parseOffset(element.content)?.let {
                        JsonPrimitive(Instant.fromEpochMilliseconds(baseMillis + it).toString())
                    } ?: element
                } else {
                    element
                }
        }

    private fun normalize(
        element: JsonElement,
        key: String?,
    ): JsonElement =
        when (element) {
            is JsonObject -> normalizeObject(element)
            is JsonArray -> JsonArray(element.map { normalize(it, key) })
            is JsonNull -> element
            is JsonPrimitive -> normalizePrimitive(element, key)
        }

    private fun normalizeObject(element: JsonObject): JsonElement {
        val error = element["error"] as? JsonObject
        if (error != null) return JsonObject(mapOf("error" to JsonObject(mapOf("code" to (error["code"] ?: JsonNull)))))
        return JsonObject(
            element.mapValues { (name, value) ->
                if (name == "games" && value is JsonArray && value.all { it is JsonObject }) {
                    gameIds(value)
                } else if (name == "games" && value is JsonArray) {
                    JsonArray(value.sortedBy { it.jsonPrimitive.long })
                } else {
                    normalize(value, name)
                }
            },
        )
    }

    private fun gameIds(games: JsonArray): JsonArray =
        JsonArray(
            games
                .map {
                    it.jsonObject
                        .getValue("igdb_game_id")
                        .jsonPrimitive.long
                }.sorted()
                .map(::JsonPrimitive),
        )

    private fun normalizePrimitive(
        element: JsonPrimitive,
        key: String?,
    ): JsonElement =
        when {
            !element.isString -> element
            key == "cursor" ->
                if (CURSOR_PLACEHOLDER.matches(element.content)) {
                    element
                } else {
                    JsonPrimitive(cursors.getOrPut(element.content) { "<cursor:${cursors.size + 1}>" })
                }
            key in INSTANT_KEYS -> JsonPrimitive(offsetOf(element.content))
            key == "updated_at" -> JsonPrimitive("<instant>")
            else -> element
        }

    private fun offsetOf(text: String): String =
        if (parseOffset(text) != null) text else offsetText(Instant.parse(text).toEpochMilliseconds() - baseMillis)
}

/**
 * Where [actual] differs from [expected] under the client's rules, as a JSON path, or null. Member order does not
 * matter, a member that is null equals one that is absent, numbers are compared by value, and arrays keep their order.
 */
internal fun firstDifference(
    expected: JsonElement?,
    actual: JsonElement?,
    path: String = "$",
): String? {
    val left = expected.takeUnless { it is JsonNull }
    val right = actual.takeUnless { it is JsonNull }
    return when {
        left == null && right == null -> null
        left is JsonObject && right is JsonObject ->
            (left.keys + right.keys).sorted().firstNotNullOfOrNull { firstDifference(left[it], right[it], "$path.$it") }
        left is JsonArray && right is JsonArray ->
            if (left.size != right.size) {
                "$path: ${left.size} items recorded, ${right.size} answered"
            } else {
                left.indices.firstNotNullOfOrNull { firstDifference(left[it], right[it], "$path[$it]") }
            }
        left is JsonPrimitive && right is JsonPrimitive && sameValue(left, right) -> null
        else -> "$path: recorded ${left ?: "nothing"}, answered ${right ?: "nothing"}"
    }
}

private fun sameValue(
    left: JsonPrimitive,
    right: JsonPrimitive,
): Boolean {
    if (!left.isString && !right.isString) {
        val a = left.doubleOrNull
        val b = right.doubleOrNull
        if (a != null && b != null) return a == b
    }
    return left.isString == right.isString && left.content == right.content
}
