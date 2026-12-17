// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import kotlinx.coroutines.flow.StateFlow

/**
 * The part of the session manager the library needs: who is signed in, a read of the stored session, and the end of
 * the session. The library takes this and not the manager, so that building it resolves nothing.
 */
internal interface SessionSource {
    val state: StateFlow<AuthState>

    /** Reads the stored session, once. Nothing else does at start-up on mobile, so the state would stay unknown. */
    suspend fun restore()

    /** Ends the session on this device, as when the server refuses it after a refresh. */
    suspend fun signedOut()
}

/** The session manager of the app, resolved the first time the library asks and never when it is built. */
internal class KoinSessionSource(
    private val manager: Lazy<SessionManager>,
) : SessionSource {
    override val state: StateFlow<AuthState> get() = manager.value.state

    override suspend fun restore() = manager.value.restore()

    override suspend fun signedOut() = manager.value.signedOut()
}
