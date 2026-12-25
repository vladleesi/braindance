// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import kotlinx.coroutines.flow.StateFlow

/** The session manager of the app, resolved the first time the library asks and never when it is built. */
internal class KoinSessionSource(
    private val manager: Lazy<SessionManager>,
) : SessionSource {
    override val state: StateFlow<AuthState> get() = manager.value.state

    override suspend fun restore() = manager.value.restore()

    override suspend fun endSessionOf(userId: String) = manager.value.endSessionOf(userId)
}
