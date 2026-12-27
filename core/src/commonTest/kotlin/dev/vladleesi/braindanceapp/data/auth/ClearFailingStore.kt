// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CompletableDeferred

/**
 * A store that cannot remove the session it holds ([failClears]) or keep a new record ([failWrites]), as a Keychain
 * that is locked or a disk that fails cannot. Removing the record of an unconfirmed revoke always works, so a test can
 * tell what the sign-out left in the store from what the revoke cleaned up. [holdRecordWrites] keeps the write of a
 * revoke's record waiting until it completes, as a slow disk would, so a test can cancel the caller meanwhile.
 */
internal class ClearFailingStore : MemoryTokenStore() {
    var failClears = false
    var failWrites = false
    var holdRecordWrites: CompletableDeferred<Unit>? = null

    override suspend fun write(session: StoredSession) {
        if (session.revokeSince != null) holdRecordWrites?.await()
        if (failWrites) error("the keychain is locked")
        super.write(session)
    }

    override suspend fun clear() {
        if (failClears) error("the keychain is locked")
        super.clear()
    }

    override suspend fun clearPendingRevoke() {
        session = null
    }
}
