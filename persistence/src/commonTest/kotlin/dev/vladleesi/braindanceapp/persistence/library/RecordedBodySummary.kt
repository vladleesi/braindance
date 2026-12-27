// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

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
