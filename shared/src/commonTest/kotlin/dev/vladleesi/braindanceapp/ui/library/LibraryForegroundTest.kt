// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.persistence.library.SyncResult
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** The sync hears of the app coming to the foreground once and leaving it once, however many windows it has (C3-19). */
class LibraryForegroundTest {
    private class CountingSync : LibrarySync {
        override val status: StateFlow<SyncStatus> = MutableStateFlow(SyncStatus.Idle)
        val events = mutableListOf<String>()

        override fun foreground() {
            events += "foreground"
        }

        override fun background() {
            events += "background"
        }

        override suspend fun refreshNow(): SyncResult = SyncResult.Synced
    }

    @Test
    fun twoHostsGiveOneForegroundAndOneBackgroundWhenTheLastOneStops() {
        val sync = CountingSync()
        val hosts = ForegroundHosts()

        hosts.start(sync)
        hosts.start(sync)
        assertEquals(listOf("foreground"), sync.events)

        hosts.stop(sync)
        assertEquals(listOf("foreground"), sync.events, "one host is still visible")

        hosts.stop(sync)
        assertEquals(listOf("foreground", "background"), sync.events)

        hosts.start(sync)
        assertEquals(listOf("foreground", "background", "foreground"), sync.events)
    }

    @Test
    fun aStopWithoutAStartDoesNothing() {
        val sync = CountingSync()
        ForegroundHosts().stop(sync)
        assertEquals(emptyList(), sync.events)
    }

    @Test
    fun hostsAreNotSharedBetweenInstances() {
        val sync = CountingSync()
        ForegroundHosts().start(sync)

        val other = ForegroundHosts()
        other.start(sync)
        other.stop(sync)

        assertEquals(
            listOf("foreground", "foreground", "background"),
            sync.events,
            "a count that lived in the process would have seen two hosts and stayed in the foreground",
        )
    }
}
