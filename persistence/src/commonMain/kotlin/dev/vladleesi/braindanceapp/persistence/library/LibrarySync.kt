// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import kotlinx.coroutines.flow.StateFlow

/** What the background sync of the library is doing, for a banner or a retry button. */
sealed interface SyncStatus {
    /** Nothing to do, or the last run succeeded. */
    data object Idle : SyncStatus

    data object Syncing : SyncStatus

    /** The last run could not reach the server. [pending] changes wait on this device. */
    data class Offline(
        val pending: Int,
    ) : SyncStatus

    /** The last run failed for [failure]. [pending] changes wait on this device. */
    data class Failed(
        val failure: LibraryFailure,
        val pending: Int,
    ) : SyncStatus
}

/** How a sync the player asked for ended. */
sealed interface SyncResult {
    data object Synced : SyncResult

    data class Failed(
        val failure: LibraryFailure,
    ) : SyncResult

    /** Nobody is signed in, or the session ended during the run. */
    data object SignedOut : SyncResult
}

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

/** Tells the library about a game the player is looking at, so a game added offline shows its name and cover. */
fun interface LibraryGameHints {
    /** [facts] come from the game's page. They fill in until the server's own facts arrive, and never replace them. */
    fun remember(
        gameId: Long,
        facts: LibraryGameFacts,
    )
}
