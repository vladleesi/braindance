// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.persistence.parseObject
import dev.vladleesi.braindanceapp.persistence.parseServerTime
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

// The server keeps a time for each field of an entry, and the later one wins. So a waiting change keeps a time for
// each field too, and goes out as one change for each time.

internal const val STATUS_FIELD = "status"
internal val DATE_FIELDS = setOf("started_on", "finished_on")

/** When [name] was last changed: its own time where one is kept, or the time of the row's newest change. */
internal fun PendingRow.timeOf(name: String): Long =
    (fieldTimes?.let(::parseObject)?.get(name) as? JsonPrimitive)?.longOrNull ?: modifiedAt

/**
 * The times to keep once [set] is merged, now, into the fields waiting in [previous]. A field [set] does not change
 * keeps its time, and the rest have the row's own. Null when every field has the row's time.
 */
internal fun fieldTimesAfter(
    previous: PendingRow?,
    set: JsonObject,
): String? {
    if (previous == null) return null
    val older =
        parseObject(previous.fields)
            .filter { (name, value) -> name !in set || set[name] == value }
            .keys
            .associateWith { JsonPrimitive(previous.timeOf(it)) }
    return older.takeIf { it.isNotEmpty() }?.let { JsonObject(it).toString() }
}

/** The fields of one change of a request, and the time they were changed. */
internal class ChangePart(
    val time: Long,
    val fields: JsonObject,
)

/**
 * The changes a row goes out as, in the order the server must apply them. The part with the status comes first,
 * because the server refuses a change that would make an entry without one. The start and the finish go together, at
 * the newer of their times, so that the server never refuses one for coming before the other.
 */
internal fun PendingRow.parts(): List<ChangePart> {
    val all = parseObject(fields)
    if (fieldTimes == null || all.isEmpty()) return listOf(ChangePart(modifiedAt, all))
    val times = all.keys.associateWith(::timeOf).toMutableMap()
    val dates = DATE_FIELDS.mapNotNull(times::get)
    if (dates.size == DATE_FIELDS.size) DATE_FIELDS.forEach { times[it] = dates.max() }
    val statusTime = times[STATUS_FIELD]
    return all.keys
        .groupBy { times.getValue(it) }
        .entries
        .sortedWith(compareBy({ it.key != statusTime }, { it.key }))
        .map { (time, names) -> ChangePart(time, JsonObject(names.associateWith { all.getValue(it) })) }
}

/**
 * Whether the server refused the part with the status for want of one, which it does only where the game was removed
 * before that status and a newer status is held. A removal made after the status would have had the part ignored.
 */
internal fun PendingRow.isBeatenByAnOlderRemoval(answers: List<SyncChangeResult>): Boolean {
    val first = answers.first()
    return first.outcome == LibraryStore.OUTCOME_REJECTED &&
        first.error == LibraryStore.ERROR_STATUS_REQUIRED &&
        STATUS_FIELD in parts().first().fields
}

/**
 * Whether a part of this change was ignored because the game had been removed elsewhere, while a newer part brought it
 * back or another device had added it again: the server holds nothing of what the part wrote, in an entry that is not
 * the one the phone knew, which [knownAddedAt] dates. A part that lost to a newer value finds that value there. A field
 * the player has written again since, as [current] shows, is not counted, because it goes out once more.
 */
internal fun PendingRow.losesPart(
    current: PendingRow,
    answers: List<SyncChangeResult>,
    knownAddedAt: Long?,
): Boolean {
    if (kind != KIND_ENTRY || removed) return false
    val entry = answers.last().entry?.takeUnless { it.removed } ?: return false
    val isAnotherEntry =
        knownAddedAt?.let { parseServerTime(entry.addedAt) != it } ?: (entry.version != LibraryStore.FIRST_VERSION)
    if (!isAnotherEntry) return false
    val held = parseObject(entry.fieldsJson())
    val waiting = parseObject(current.fields)
    return parts().zip(answers).any { (part, answer) ->
        answer.outcome == LibraryStore.OUTCOME_IGNORED &&
            part.fields.any { (name, value) ->
                name != STATUS_FIELD && value !is JsonNull && name !in held && waiting[name] == value
            }
    }
}

/**
 * One answer for a change that went out as [parts] changes, from the server's answers to them in order. Null when one
 * is missing. A deferred part defers it, then an outcome this app does not know leaves it unsettled, then a refused
 * part refuses it with its code. Otherwise the last entry is what the server holds after all of them.
 */
internal fun List<SyncChangeResult>.combined(parts: Int): SyncChangeResult? {
    if (size < parts) return null
    val known = setOf(LibraryStore.OUTCOME_APPLIED, LibraryStore.OUTCOME_IGNORED, LibraryStore.OUTCOME_REJECTED)
    val decisive =
        firstOrNull { it.outcome == LibraryStore.OUTCOME_DEFERRED }
            ?: firstOrNull { it.outcome !in known }
            ?: firstOrNull { it.outcome == LibraryStore.OUTCOME_REJECTED }
    if (decisive != null) return decisive
    val applied = any { it.outcome == LibraryStore.OUTCOME_APPLIED }
    return if (applied) last().copy(outcome = LibraryStore.OUTCOME_APPLIED) else last()
}
