// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.persistence.library.SyncResult
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A sync whose status a test sets and whose triggers it counts. */
internal class FakeLibrarySync(
    private val log: MutableList<String> = mutableListOf(),
) : LibrarySync {
    val mutableStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    override val status: StateFlow<SyncStatus> = mutableStatus
    var foregrounds = 0
    var backgrounds = 0
    var refreshes = 0

    override fun foreground() {
        foregrounds += 1
    }

    override fun background() {
        backgrounds += 1
    }

    override suspend fun refreshNow(): SyncResult {
        refreshes += 1
        log += "refreshNow"
        return SyncResult.Synced
    }
}
