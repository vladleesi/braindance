// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.flow.StateFlow

/**
 * The part of the session manager the library needs: who is signed in, a read of the stored session, and the end of
 * the session. The library takes this and not the manager, so that building it resolves nothing.
 */
internal interface SessionSource {
    val state: StateFlow<AuthState>

    /** Reads the stored session, once. Nothing else does at start-up on mobile, so the state would stay unknown. */
    suspend fun restore()

    /**
     * Ends the session on this device when it is still [userId]'s, as when the server refuses it after a refresh. A
     * session that already ended, or became another account's, is left alone.
     */
    suspend fun endSessionOf(userId: String)
}
