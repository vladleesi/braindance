// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.SignedInMarker
import kotlin.js.JsExport

/**
 * What the page's back and forward cache guard asks of the session, and the one thing it tells it to do. The guard is
 * TypeScript (`bridge/pageCacheGuard.ts`), since only the web has such a cache. Kotlin stays the only reader of the
 * signed-in flag and the only owner of the session, so these three answers are all the guard gets.
 */
@JsExport
class PageCacheAccess internal constructor(
    private val auth: AuthRepository,
    private val session: SessionManager,
    private val marker: () -> SignedInMarker,
) {
    /** The signed-in account's ID, or null for a guest and for a session that is not known yet. */
    fun signedInUserId(): String? = (auth.state.value as? AuthState.SignedIn)?.userId

    /** What the browser's flag says about the account that is signed in. */
    fun storedAccount(): StoredAccount =
        when (val stored = marker()) {
            SignedInMarker.Absent -> StoredAccount(StoredAccountKind.None, null)
            is SignedInMarker.User -> StoredAccount(StoredAccountKind.User, stored.userId)
            SignedInMarker.Unreadable -> StoredAccount(StoredAccountKind.Unreadable, null)
        }

    /**
     * Forgets the session in memory, so no request leaves with the old token. It touches neither storage nor the
     * backend, and what began before it stores or publishes nothing afterwards.
     */
    fun dropSession() = session.dropFromMemory()
}
