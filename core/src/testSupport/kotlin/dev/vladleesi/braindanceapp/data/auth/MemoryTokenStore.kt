// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * A token store that keeps the session in memory. It lives in the shared test support so that the persistence module's
 * sign-out journeys run the real session manager over it, and they open it to slow the store down.
 */
open class MemoryTokenStore : TokenStore {
    var session: StoredSession? = null

    override suspend fun read() = session

    override suspend fun write(session: StoredSession) {
        this.session = session
    }

    override suspend fun clear() {
        session = null
    }
}
