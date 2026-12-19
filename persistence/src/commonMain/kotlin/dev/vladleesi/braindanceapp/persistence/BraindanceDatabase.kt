// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import dev.vladleesi.braindanceapp.persistence.library.EntryDao
import dev.vladleesi.braindanceapp.persistence.library.EntryRow
import dev.vladleesi.braindanceapp.persistence.library.GameDao
import dev.vladleesi.braindanceapp.persistence.library.GameRow
import dev.vladleesi.braindanceapp.persistence.library.ListDao
import dev.vladleesi.braindanceapp.persistence.library.ListItemCountDao
import dev.vladleesi.braindanceapp.persistence.library.ListItemDao
import dev.vladleesi.braindanceapp.persistence.library.ListItemRow
import dev.vladleesi.braindanceapp.persistence.library.ListItemRowsDao
import dev.vladleesi.braindanceapp.persistence.library.ListRow
import dev.vladleesi.braindanceapp.persistence.library.PendingDao
import dev.vladleesi.braindanceapp.persistence.library.PendingQueueDao
import dev.vladleesi.braindanceapp.persistence.library.PendingRow
import dev.vladleesi.braindanceapp.persistence.library.SyncStateDao
import dev.vladleesi.braindanceapp.persistence.library.SyncStateRow

/**
 * The one on-device database. Each feature that works offline adds its entities and DAOs in a package of its own, and
 * a migration when the schema changes: the library is the first. Version 1 is exported to `persistence/schemas`.
 *
 * The library's tables (schema version 1): times are epoch milliseconds, because the server's timestamps carry a
 * varying number of fractional digits and cannot be sorted as text. There are no foreign keys: the feed can deliver a
 * list's item before the list itself, and orphans are swept after a full resync. "Effective" columns hold what the
 * player sees: the server's state with the local, unsent intent applied. The `server_*` columns hold the last state the
 * server told this device about, so a rejected change can be taken back.
 *
 * Version history: every future version adds a real migration from the one before, and `MigrationTest` checks it from
 * every earlier exported schema. The only destructive fallback is a downgrade, for testers who install an older build.
 */
@Database(
    entities = [
        EntryRow::class,
        GameRow::class,
        ListRow::class,
        ListItemRow::class,
        PendingRow::class,
        SyncStateRow::class,
    ],
    version = 1,
    exportSchema = true,
)
@ConstructedBy(BraindanceDatabaseConstructor::class)
internal abstract class BraindanceDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao

    abstract fun games(): GameDao

    abstract fun lists(): ListDao

    abstract fun listItems(): ListItemDao

    abstract fun listItemCounts(): ListItemCountDao

    abstract fun listItemRows(): ListItemRowsDao

    abstract fun pending(): PendingDao

    abstract fun queue(): PendingQueueDao

    abstract fun syncState(): SyncStateDao
}
