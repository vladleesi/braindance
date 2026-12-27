// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.time.Instant

private val CURSOR_PLACEHOLDER = Regex("<cursor:\\d+>")
private val ETAG_PLACEHOLDER = Regex("<etag:\\d+>")
private val INSTANT_KEYS = setOf("modified_at", "added_at", "created_at")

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
