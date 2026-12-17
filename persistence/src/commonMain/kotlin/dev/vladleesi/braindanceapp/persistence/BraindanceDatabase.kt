// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import dev.vladleesi.braindanceapp.persistence.library.EntryDao
import dev.vladleesi.braindanceapp.persistence.library.EntryRow
import dev.vladleesi.braindanceapp.persistence.library.GameDao
import dev.vladleesi.braindanceapp.persistence.library.GameRow
import dev.vladleesi.braindanceapp.persistence.library.ListDao
import dev.vladleesi.braindanceapp.persistence.library.ListItemCountDao
import dev.vladleesi.braindanceapp.persistence.library.ListItemDao
import dev.vladleesi.braindanceapp.persistence.library.ListItemRow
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

    abstract fun pending(): PendingDao

    abstract fun queue(): PendingQueueDao

    abstract fun syncState(): SyncStateDao
}

// Room generates the actual object for each target.
internal expect object BraindanceDatabaseConstructor : RoomDatabaseConstructor<BraindanceDatabase> {
    override fun initialize(): BraindanceDatabase
}
