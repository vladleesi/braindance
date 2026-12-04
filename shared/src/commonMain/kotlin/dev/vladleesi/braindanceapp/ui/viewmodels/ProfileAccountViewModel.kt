// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What Profile's account card shows. */
sealed interface ProfileAccount {
    data object Guest : ProfileAccount

    /** [name] is the account's display name or first address, once loaded. */
    data class SignedIn(
        val name: String?,
    ) : ProfileAccount
}

/** Follows the session: reads it from the device once, then names the signed-in account. */
class ProfileAccountViewModel(
    private val repository: AuthRepository,
) : ViewModel() {
    private val mutableAccount = MutableStateFlow<ProfileAccount>(ProfileAccount.Guest)
    val account: StateFlow<ProfileAccount> = mutableAccount.asStateFlow()

    init {
        viewModelScope.launch { repository.restore() }
        viewModelScope.launch {
            // A newer state cancels the name lookup for an older one.
            repository.state.collectLatest { state ->
                when (state) {
                    AuthState.Unknown, AuthState.SignedOut -> mutableAccount.value = ProfileAccount.Guest
                    is AuthState.SignedIn -> {
                        mutableAccount.value =
                            ProfileAccount.SignedIn(name = (account.value as? ProfileAccount.SignedIn)?.name)
                        val loaded = repository.account()
                        if (loaded is AuthResult.Success) {
                            val name =
                                loaded.value.displayName ?: loaded.value.identities.firstNotNullOfOrNull { it.email }
                            mutableAccount.value = ProfileAccount.SignedIn(name)
                        }
                    }
                }
            }
        }
    }
}
