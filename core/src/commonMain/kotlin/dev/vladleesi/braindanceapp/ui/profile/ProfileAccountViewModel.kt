// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AccountReadMaxAge
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.displayLabel
import dev.vladleesi.braindanceapp.data.auth.firstAddress
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Profile's account card shows. */
sealed interface ProfileAccount {
    data object Guest : ProfileAccount

    /**
     * [name] is the profile's display name, else its username, else the account's first address, as soon as it is
     * known: from the last account read or this device's remembered name, else after one request. It is never the name
     * the person signed up with. While that request runs without a name, [resolving] is true and the card shows a
     * placeholder instead of a wrong word. If it fails, the card says "Signed in".
     *
     * [email] is the account's first address, shown under the name. It comes only from the last full account read of
     * this same user, never from this device's remembered name, and stays null until that read exists and when it
     * would repeat [name]. The last read leads over the remembered name, which can be older, such as after a profile
     * save whose write to the session store was refused.
     */
    data class SignedIn(
        val name: String?,
        val resolving: Boolean = false,
        val email: String? = null,
    ) : ProfileAccount
}

/**
 * Follows the session: reads it from the device once, then reads the signed-in account (its name, devices, and
 * passkeys) so Account opens with it, and names the account from it.
 */
class ProfileAccountViewModel(
    private val repository: AuthRepository,
) : ViewModel() {
    // Counts the name reads in flight for the current user; the card only waits while there is no name yet.
    private val resolving = MutableStateFlow(false)

    val account: StateFlow<ProfileAccount> =
        combine(repository.state, repository.accountSnapshot, resolving) { state, snapshot, resolving ->
            when (state) {
                AuthState.Unknown, AuthState.SignedOut -> ProfileAccount.Guest
                is AuthState.SignedIn -> {
                    val readAccount = snapshot?.takeIf { it.userId == state.userId }?.account
                    // Once the account was read, its answer decides, also when it has no name. An older label can be
                    // wrong.
                    val name = if (readAccount != null) readAccount.displayLabel() else state.label
                    val email = readAccount?.firstAddress()?.takeIf { it != name }
                    ProfileAccount.SignedIn(name = name, resolving = name == null && resolving, email = email)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileAccount.Guest)

    init {
        viewModelScope.launch {
            // A session store that cannot be read now, such as a locked Keychain, leaves the state unknown, which the
            // card shows as a guest. It must not end the app: nothing else catches what a launch throws.
            try {
                repository.restore()
            } catch (
                @Suppress("SwallowedException") error: AuthException,
            ) {
                BLogger.warning(message = "The stored session could not be read: ${error.problem}")
            }
        }
        viewModelScope.launch {
            // Once per signed-in user, whatever the card already shows: the name may have changed elsewhere.
            repository.state
                .map { (it as? AuthState.SignedIn)?.userId }
                .distinctUntilChanged()
                .collectLatest { userId ->
                    resolving.value = false
                    if (userId == null) return@collectLatest
                    resolving.value = true
                    try {
                        repository.refreshAccount(maxAge = AccountReadMaxAge)
                    } finally {
                        resolving.value = false
                    }
                }
        }
    }
}
