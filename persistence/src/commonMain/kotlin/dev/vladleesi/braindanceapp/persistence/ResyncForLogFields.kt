// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Version 3 keeps the copy, edition and achievements of an entry among its optional fields. An app of version 2
 * dropped them from every answer, and the feed sends an entry again only when it changes, so what the web app saved
 * would never arrive. The next sync therefore reads everything once more, as a resync does: rows stay, and so do the
 * changes waiting to be sent.
 */
internal class ResyncForLogFields : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("UPDATE sync_state SET cursor = NULL, resyncing = 1, generation = generation + 1")
    }
}
