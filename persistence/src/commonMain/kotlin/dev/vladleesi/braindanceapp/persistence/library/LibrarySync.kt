// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.coroutines.flow.StateFlow

/**
 * The triggers of the library's sync with the server. Everything else about it is automatic: it runs when a signed-in
 * account is adopted, shortly after a local change, and when the app comes to the foreground.
 */
interface LibrarySync {
    val status: StateFlow<SyncStatus>

    /** The app is visible again. Starts a run, but at most one a minute. */
    fun foreground()

    /** The app is no longer visible: waiting retries and timers pause until [foreground]. */
    fun background()

    /** Syncs now, for a pull to refresh. Skips backoff but not a wait the server asked for. */
    suspend fun refreshNow(): SyncResult
}
