// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.RoomDatabaseConstructor

// Room generates the actual object for each target.
internal expect object BraindanceDatabaseConstructor : RoomDatabaseConstructor<BraindanceDatabase> {
    override fun initialize(): BraindanceDatabase
}
