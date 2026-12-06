// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AccountLoad {
    data object Loading : AccountLoad

    data class Loaded(
        val account: Account,
        val sessions: List<DeviceSession>,
        val passkeys: List<Passkey>,
    ) : AccountLoad

    data class Failed(
        val problem: AuthProblem,
    ) : AccountLoad
}

/** A focused step that replaces the page until it is done or cancelled. */
sealed interface AccountPanel {
    data class AuthenticatorSetup(
        val secret: String,
        val otpauthUri: String,
    ) : AccountPanel

    /** Shown once: after turning on the authenticator app or getting new codes. */
    data class RecoveryCodes(
        val codes: List<String>,
    ) : AccountPanel

    data class SetPassword(
        val changing: Boolean,
    ) : AccountPanel

    data class AddEmail(
        /** Null until a code was sent to the address. */
        val codeSentTo: String?,
    ) : AccountPanel

    data object ConfirmDelete : AccountPanel

    /** A sensitive change needs a fresh second factor ([withAuthenticator]) or a recent sign-in. */
    data class StepUp(
        val withAuthenticator: Boolean,
    ) : AccountPanel
}

enum class AccountNotice {
    PasswordSaved,
    EmailAdded,
}

data class AccountUiState(
    val load: AccountLoad = AccountLoad.Loading,
    val panel: AccountPanel? = null,
    val busy: Boolean = false,
    val problem: AuthProblem? = null,
    val notice: AccountNotice? = null,
    /** The session ended (signed out, deleted, or refused): the screen leaves. */
    val signedOut: Boolean = false,
)

/**
 * The account page. One change runs at a time. A change the backend refuses for a missing step-up opens [AccountPanel.StepUp]
 * and runs again once the step-up passes, so the person does not repeat it.
 */
@Suppress("TooManyFunctions")
class AccountViewModel(
    private val repository: AuthRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = mutableState.asStateFlow()
    private var job: Job? = null
    private var awaitingStepUp: (suspend () -> AuthResult<*>)? = null

    /** Loads the page from scratch, with placeholders while it waits. */
    fun load() = loadAccount(showPlaceholders = true)

    /** Loads again in the background: what is on screen stays until the new data replaces it. */
    private fun reload() = loadAccount(showPlaceholders = state.value.load !is AccountLoad.Loaded)

    private fun loadAccount(showPlaceholders: Boolean) {
        job?.cancel()
        job =
            viewModelScope.launch {
                if (showPlaceholders) mutableState.update { it.copy(load = AccountLoad.Loading, problem = null) }
                val loaded = fetch()
                mutableState.update { current ->
                    val failed = (loaded as? AccountLoad.Failed)?.problem
                    when {
                        failed == AuthProblem.SessionEnded -> current.copy(load = loaded, signedOut = true)
                        // A background reload that fails keeps the page that is showing and says so.
                        failed != null && !showPlaceholders -> current.copy(problem = failed)
                        else -> current.copy(load = loaded)
                    }
                }
            }
    }

    private suspend fun fetch(): AccountLoad =
        coroutineScope {
            when (val ready = repository.prepareSession()) {
                is AuthResult.Failure -> return@coroutineScope AccountLoad.Failed(ready.problem)
                is AuthResult.Success ->
                    if (!ready.value) {
                        return@coroutineScope AccountLoad.Failed(
                            AuthProblem.SessionEnded,
                        )
                    }
            }
            val account = async { repository.account() }
            val sessions = async { repository.sessions() }
            val passkeys = async { repository.passkeys() }
            when (val me = account.await()) {
                is AuthResult.Failure -> AccountLoad.Failed(me.problem)
                is AuthResult.Success ->
                    AccountLoad.Loaded(
                        account = me.value,
                        sessions = (sessions.await() as? AuthResult.Success)?.value.orEmpty(),
                        passkeys = (passkeys.await() as? AuthResult.Success)?.value.orEmpty(),
                    )
            }
        }

    fun dismissPanel() {
        if (state.value.busy) return
        awaitingStepUp = null
        mutableState.update { it.copy(panel = null, problem = null) }
    }

    fun showPanel(panel: AccountPanel) {
        if (state.value.busy) return
        mutableState.update { it.copy(panel = panel, problem = null, notice = null) }
    }

    // Sign-in methods

    fun link(
        provider: NativeProvider,
        credential: suspend (String) -> ProviderCredential,
    ) = change { repository.link(provider, credential) }

    fun unlink(identityId: String) = change { repository.unlink(identityId) }

    // Security

    fun startAuthenticatorSetup() =
        change(reload = false) {
            repository.startAuthenticatorSetup().also { result ->
                if (result is AuthResult.Success) {
                    showPanelNow(AccountPanel.AuthenticatorSetup(result.value.secret, result.value.otpauthUri))
                }
            }
        }

    fun confirmAuthenticator(code: String) =
        change {
            repository.confirmAuthenticator(code).also { result ->
                if (result is AuthResult.Success) showPanelNow(AccountPanel.RecoveryCodes(result.value))
            }
        }

    fun turnOffAuthenticator() = change { repository.turnOffAuthenticator() }

    fun newRecoveryCodes() =
        change {
            repository.newRecoveryCodes().also { result ->
                if (result is AuthResult.Success) showPanelNow(AccountPanel.RecoveryCodes(result.value))
            }
        }

    fun addPasskey(create: suspend (String) -> String) = change { repository.addPasskey(create, name = null) }

    fun removePasskey(id: String) = change { repository.removePasskey(id) }

    fun setPassword(password: String) =
        change(notice = AccountNotice.PasswordSaved) { repository.setPassword(password) }

    fun removePassword() = change { repository.removePassword() }

    fun addEmailStart(email: String) =
        change(reload = false) {
            repository.addEmailStart(email).also { result ->
                if (result is AuthResult.Success) showPanelNow(AccountPanel.AddEmail(codeSentTo = email.trim()))
            }
        }

    fun addEmailVerify(code: String) =
        change(notice = AccountNotice.EmailAdded) {
            val email =
                (state.value.panel as? AccountPanel.AddEmail)?.codeSentTo ?: return@change AuthResult.Success(Unit)
            repository.addEmailVerify(email, code)
        }

    // Step-up

    fun stepUpWithCode(code: String) = stepUp { repository.stepUpWithCode(code) }

    fun stepUpWithRecoveryCode(code: String) = stepUp { repository.stepUpWithRecoveryCode(code) }

    fun stepUpWithPasskey(assert: suspend (String) -> String) = stepUp { repository.stepUpWithPasskey(assert) }

    // Devices and the account

    /**
     * The list drops the device at once: nothing else on the page changed, so it is not loaded again. A device that is
     * already gone (signed out from another screen) counts as done. After any other failure the page is read again,
     * since what it shows may no longer be true.
     */
    fun revokeSession(id: String) =
        change(reload = false) {
            when (val result = repository.revokeSession(id)) {
                is AuthResult.Success -> result.also { dropSession(id) }
                is AuthResult.Failure ->
                    when (result.problem) {
                        AuthProblem.NotFound -> AuthResult.Success(Unit).also { dropSession(id) }
                        AuthProblem.SessionEnded -> result
                        else -> result.also { reload() }
                    }
            }
        }

    private fun dropSession(id: String) {
        mutableState.update { s ->
            val load = s.load as? AccountLoad.Loaded ?: return@update s
            s.copy(load = load.copy(sessions = load.sessions.filterNot { it.id == id }))
        }
    }

    fun signOut() =
        exclusive {
            repository.signOut()
            mutableState.update { it.copy(signedOut = true) }
        }

    fun signOutEverywhere() =
        change(reload = false) {
            repository.signOutEverywhere().also {
                if (it is AuthResult.Success) {
                    mutableState.update { s ->
                        s.copy(signedOut = true)
                    }
                }
            }
        }

    fun deleteAccount() =
        change(reload = false) {
            repository.deleteAccount().also {
                if (it is AuthResult.Success) {
                    mutableState.update { s ->
                        s.copy(signedOut = true)
                    }
                }
            }
        }

    /**
     * Runs a change. On success the panel closes (unless the change opened the next one) and the page reloads. On a
     * step-up demand the change waits for the step-up and runs again after it.
     */
    private fun change(
        reload: Boolean = true,
        notice: AccountNotice? = null,
        action: suspend () -> AuthResult<*>,
    ) = exclusive {
        val panelBefore = state.value.panel
        when (val result = action()) {
            is AuthResult.Success -> {
                mutableState.update {
                    it.copy(panel = if (it.panel == panelBefore) null else it.panel, notice = notice ?: it.notice)
                }
                if (reload) reload()
            }
            is AuthResult.Failure -> fail(result.problem, retry = action, notice = notice)
        }
    }

    private fun stepUp(action: suspend () -> AuthResult<Unit>) =
        exclusive {
            when (val result = action()) {
                is AuthResult.Failure -> mutableState.update { it.copy(problem = result.problem) }
                is AuthResult.Success -> {
                    val pending = awaitingStepUp
                    awaitingStepUp = null
                    mutableState.update { it.copy(panel = null) }
                    if (pending != null) {
                        when (val retried = pending()) {
                            is AuthResult.Success -> reload()
                            is AuthResult.Failure -> mutableState.update { it.copy(problem = retried.problem) }
                        }
                    }
                }
            }
        }

    private fun fail(
        problem: AuthProblem,
        retry: suspend () -> AuthResult<*>,
        notice: AccountNotice?,
    ) {
        when (problem) {
            is AuthProblem.StepUpRequired -> {
                awaitingStepUp = {
                    retry().also { result ->
                        if (result is AuthResult.Success &&
                            notice != null
                        ) {
                            mutableState.update { it.copy(notice = notice) }
                        }
                    }
                }
                mutableState.update { it.copy(panel = AccountPanel.StepUp(problem.withAuthenticator), problem = null) }
            }
            AuthProblem.SessionEnded -> mutableState.update { it.copy(signedOut = true) }
            AuthProblem.Cancelled -> Unit
            else -> mutableState.update { it.copy(problem = problem) }
        }
    }

    private fun showPanelNow(panel: AccountPanel) {
        mutableState.update { it.copy(panel = panel, problem = null) }
    }

    private fun exclusive(block: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, problem = null, notice = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
