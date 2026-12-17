// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

// Text columns that hold JSON, and the time and date formats the server uses.

private val json = Json

internal val EMPTY_OBJECT = JsonObject(emptyMap())

/** The keys of an entry's optional fields, as the API names them. */
internal val ENTRY_FIELD_KEYS = listOf("rating", "hours", "platform_id", "started_on", "finished_on", "notes")

internal fun parseObject(text: String?): JsonObject =
    text?.let { json.parseToJsonElement(it) as? JsonObject } ?: EMPTY_OBJECT

/** The object with null values removed and keys sorted, so equal fields compare equal as text. Empty becomes null. */
internal fun normalizedFields(fields: JsonObject): String? {
    val kept =
        fields
            .filterValues { it !is JsonNull }
            .entries
            .sortedBy { it.key }
            .associate { it.key to it.value }
    return if (kept.isEmpty()) null else JsonObject(kept).toString()
}

internal fun normalizedFields(text: String?): String? = normalizedFields(parseObject(text))

/** The optional fields of a server entry, as normalized JSON text. */
internal fun LibraryEntry.fieldsJson(): String? =
    normalizedFields(
        JsonObject(
            buildMap<String, JsonElement> {
                rating?.let { put("rating", JsonPrimitive(it)) }
                hours?.let { put("hours", JsonPrimitive(it)) }
                platformId?.let { put("platform_id", JsonPrimitive(it)) }
                startedOn?.let { put("started_on", JsonPrimitive(it)) }
                finishedOn?.let { put("finished_on", JsonPrimitive(it)) }
                notes?.let { put("notes", JsonPrimitive(it)) }
            },
        ),
    )

/** The time of a server timestamp such as `2026-12-13T09:17:06.123456Z`, in epoch milliseconds. */
internal fun parseServerTime(text: String): Long = Instant.parse(text).toEpochMilliseconds()

internal fun formatTime(epochMillis: Long): String = Instant.fromEpochMilliseconds(epochMillis).toString()

/**
 * The last day of the release period that starts on [start], which is how the server sorts releases: a day is itself,
 * and a month, quarter, or year ends on its last day. Null for a date or precision this app does not know.
 */
internal fun releaseEnd(
    start: String,
    precision: String,
): String? {
    val date = runCatching { LocalDate.parse(start) }.getOrNull() ?: return null
    val (firstMonth, months) =
        when (precision) {
            "day" -> return date.toString()
            "month" -> (date.month.ordinal + 1) to 1
            "quarter" -> (date.month.ordinal / QUARTER_MONTHS * QUARTER_MONTHS + 1) to QUARTER_MONTHS
            "year" -> 1 to YEAR_MONTHS
            else -> return null
        }
    val first = LocalDate(date.year, firstMonth, 1)
    return first.plus(DatePeriod(months = months)).plus(DatePeriod(days = -1)).toString()
}

private const val QUARTER_MONTHS = 3
private const val YEAR_MONTHS = 12
