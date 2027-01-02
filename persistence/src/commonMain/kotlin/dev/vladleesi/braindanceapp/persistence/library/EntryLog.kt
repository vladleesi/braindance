// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogSummary
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.persistence.normalizedJson
import dev.vladleesi.braindanceapp.persistence.parseObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * This row as the log editor reads and saves it, and as a removal takes it: with the server's values wherever
 * [waiting], the change not yet settled, writes nothing. A pull keeps them apart while a change waits, and neither a
 * save nor an Undo may replace one of them unseen.
 */
internal fun EntryRow.withServerValues(waiting: PendingRow?): EntryRow =
    if (waiting == null) this else overServer(parseObject(waiting.fields), serverStatus, serverFields)

/**
 * This row with the [server] status and [fields] under what the player's own change [written] holds. The wishlist has
 * no log, so a row the server holds there, or not at all, stays as it is.
 */
internal fun EntryRow.overServer(
    written: JsonObject,
    server: String?,
    fields: String?,
): EntryRow {
    if (server == null || server == LibraryStatus.Wishlist.apiName) return this
    return copy(
        status = if (STATUS_FIELD in written) status else server,
        fields = normalizedJson(JsonObject(parseObject(fields) + (written - STATUS_FIELD))),
    )
}

/** The log in this row's status and fields, at the version the server gave last, or 0 for one it has not seen. */
internal fun EntryRow.toGameLog(): GameLog {
    val values = parseObject(fields)
    return GameLog(
        version = serverVersion ?: 0,
        status = LibraryStatus.fromApiName(status),
        rating = values.text("rating"),
        hours = values.primitive("hours")?.doubleOrNull,
        platformId = values.primitive("platform_id")?.intOrNull,
        startedOn = values.text("started_on"),
        finishedOn = values.text("finished_on"),
        notes = values.text("notes").orEmpty(),
        copy = (values["owned_copy"] as? JsonObject)?.let { Json.decodeFromJsonElement(OwnedCopy.serializer(), it) },
        editionId = values.primitive("edition_id")?.longOrNull,
        allAchievements = values.primitive("all_achievements")?.booleanOrNull == true,
    )
}

/** What a game's page shows of the log in [fields] without opening it, or null when none of that is filled in. */
internal fun logSummaryOf(fields: String?): LogSummary? {
    val values = parseObject(fields)
    val rating = values.text("rating")
    val hours = values.primitive("hours")?.doubleOrNull
    val platformId = values.primitive("platform_id")?.intOrNull
    return LogSummary(rating, hours, platformId).takeIf { rating != null || hours != null || platformId != null }
}

private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

private fun JsonObject.text(key: String): String? = primitive(key)?.takeIf { it.isString }?.content
