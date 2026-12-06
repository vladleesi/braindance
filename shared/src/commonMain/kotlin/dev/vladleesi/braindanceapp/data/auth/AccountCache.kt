// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Instant

/** The account page's data as last read, and when. Held in memory only. */
data class AccountSnapshot(
    val account: Account,
    val sessions: List<DeviceSession>,
    val passkeys: List<Passkey>,
    val fetchedAt: Instant,
) {
    val userId: String get() = account.id
}

/**
 * The last account read, shared by the screens that show it, so Profile names the account at once and Account opens
 * with what it showed last time while it reads again in the background (stale-while-revalidate).
 *
 * It lives in memory, never on disk or in browser storage: it holds device names and addresses, which are not worth
 * persisting for a faster first frame. Whatever ends a session ([clear]) empties it, so one person's account can never
 * show for another, and [AuthRepository] ignores a snapshot that is not the signed-in user's.
 */
class AccountCache {
    private val mutableSnapshot = MutableStateFlow<AccountSnapshot?>(null)
    val snapshot: StateFlow<AccountSnapshot?> = mutableSnapshot.asStateFlow()

    fun put(snapshot: AccountSnapshot) {
        mutableSnapshot.value = snapshot
    }

    /** Changes the cached snapshot in place, such as dropping a device the person just signed out. */
    fun update(transform: (AccountSnapshot) -> AccountSnapshot) {
        mutableSnapshot.value = mutableSnapshot.value?.let(transform)
    }

    fun clear() {
        mutableSnapshot.value = null
    }
}
