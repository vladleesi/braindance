// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogSummary
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.persistence.parseObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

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
