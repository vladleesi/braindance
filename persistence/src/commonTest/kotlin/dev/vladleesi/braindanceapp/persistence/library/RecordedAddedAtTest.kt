// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The recorded answers of the real server hold what visit counting relies on to tell an entry that a change made from
 * one that was there: `added_at` starts at the change's own time when the entry is made, and stays through a change of
 * status. A game that moves between the wishlist and the collection starts it again, and a change dated ahead of the
 * server's clock starts it at the server's time. A list that is made is at version 1, and every change of it makes
 * another version.
 */
class RecordedAddedAtTest {
    private class Held(
        val status: String?,
        val addedAt: Long,
    )

    private fun side(status: String?) = status == "wishlist"

    @Test
    fun anEntryAChangeMakesStartsAddedAtAtTheChangeAndAnEntryThatWasThereKeepsIt() {
        val failures = mutableListOf<String>()
        var made = 0
        var kept = 0
        for (scenario in loadRecordings().filter { it.id.startsWith("ES-") || it.id.startsWith("ER-") }) {
            val held = HashMap<Long, Held>()
            for ((index, step) in scenario.steps.withIndex()) {
                if (!step.request.path.endsWith("/sync")) continue
                val changes =
                    step.request.body
                        ?.jsonObject
                        ?.get("changes")
                        ?.jsonArray ?: continue
                val results =
                    step.answer.body
                        ?.jsonObject
                        ?.get("results")
                        ?.jsonArray ?: continue
                if (changes.size != results.size) continue
                for ((change, result) in changes.zip(results)) {
                    val entry = result.jsonObject["entry"]?.takeIf { it !is JsonNull }?.jsonObject ?: continue
                    if (result.jsonObject
                            .getValue("outcome")
                            .jsonPrimitive.content != "applied"
                    ) {
                        continue
                    }
                    val game = entry.getValue("igdb_game_id").jsonPrimitive.long
                    val addedAt = offset(entry, "added_at")
                    if (entry.getValue("removed").jsonPrimitive.booleanOrNull == true) {
                        held[game] = Held(null, addedAt)
                        continue
                    }
                    val status = entry.getValue("status").jsonPrimitive.content
                    val modifiedAt = offset(change.jsonObject, "modified_at")
                    val makesIt = minOf(modifiedAt, step.atMillis)
                    val before = held[game]
                    val where = "${scenario.id} step ${index + 1} game $game"
                    val version = entry.getValue("version").jsonPrimitive.long
                    if (version == 1L &&
                        before?.status != null
                    ) {
                        failures += "$where: version 1 for an entry that was there"
                    }
                    if (before?.status == null || side(before.status) != side(status)) {
                        made += 1
                        if (addedAt !=
                            makesIt
                        ) {
                            failures += "$where: made or crossed, but added_at is not the change's time"
                        }
                    } else {
                        kept += 1
                        if (addedAt != before.addedAt) failures += "$where: changed in place, but added_at moved"
                        val alone =
                            changes.count { it.jsonObject["igdb_game_id"] == change.jsonObject["igdb_game_id"] } == 1
                        if (alone &&
                            addedAt == modifiedAt
                        ) {
                            failures += "$where: a change in place has the change's time"
                        }
                    }
                    held[game] = Held(status, addedAt)
                }
            }
        }

        assertEquals(emptyList(), failures)
        assertTrue(made > 10 && kept > 3, "the recordings hold both: $made made, $kept kept")
    }

    @Test
    fun aListThatAChangeMakesIsAtVersionOneAndEveryChangeOfItIsNot() {
        val failures = mutableListOf<String>()
        var made = 0
        var changed = 0
        for (scenario in loadRecordings().filter { it.id.startsWith("LC-") }) {
            val seen = HashSet<String>()
            for ((index, step) in scenario.steps.withIndex()) {
                if (!step.request.path.endsWith("/sync")) continue
                val results =
                    step.answer.body
                        ?.jsonObject
                        ?.get("results")
                        ?.jsonArray ?: continue
                for (result in results) {
                    val list = result.jsonObject["list"]?.takeIf { it !is JsonNull }?.jsonObject ?: continue
                    if (result.jsonObject
                            .getValue("outcome")
                            .jsonPrimitive.content != "applied"
                    ) {
                        continue
                    }
                    val id = list.getValue("id").jsonPrimitive.content
                    val version = list.getValue("version").jsonPrimitive.long
                    val first = seen.add(id)
                    if (first || version == 1L) made += 1 else changed += 1
                    if (first != (version == 1L) && list.getValue("deleted").jsonPrimitive.booleanOrNull != true) {
                        failures += "${scenario.id} step ${index + 1}: version $version of a list seen first=$first"
                    }
                }
            }
        }

        assertEquals(emptyList(), failures)
        assertTrue(made > 5 && changed > 3, "the recordings hold both: $made made, $changed changed")
    }

    private fun offset(
        json: JsonObject,
        key: String,
    ): Long =
        checkNotNull(parseOffset(json.getValue(key).jsonPrimitive.content)) {
            key
        }
}
