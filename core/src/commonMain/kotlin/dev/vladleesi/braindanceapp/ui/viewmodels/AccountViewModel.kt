// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AccountSnapshot
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.data.auth.PersonAsked
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration

sealed interface AccountLoad {
    data object Loading : AccountLoad

    data class Loaded(
        val account: Account,
        val sessions: List<DeviceSession>,
        val passkeys: List<Passkey>,
        /** The passkeys could not be read, so [passkeys] is not "none": Account says so and offers no Add. */
        val passkeysUnread: Boolean = false,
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

    /** Asks before replacing the recovery codes, as the current ones stop working. Nothing is sent until confirmed. */
    data object ConfirmNewRecoveryCodes : AccountPanel

    /** A sensitive change needs a fresh second factor ([withAuthenticator]) or a recent sign-in. */
    data class StepUp(
        val withAuthenticator: Boolean,
    ) : AccountPanel
}

enum class AccountNotice {
    PasswordSaved,
    EmailAdded,

    /** A sign-in provider was connected in the browser, which came back from the provider's page. */
    ProviderConnected,
}

/** Where adding a passkey is: [Opening] while the options are fetched and the device's sheet is open, then [Saving]. */
enum class PasskeyStep {
    Idle,
    Opening,
    Saving,
}

data class AccountUiState(
    val load: AccountLoad = AccountLoad.Loading,
    val panel: AccountPanel? = null,
    val busy: Boolean = false,
    val problem: AuthProblem? = null,
    val notice: AccountNotice? = null,
    val passkeyStep: PasskeyStep = PasskeyStep.Idle,
    /** The account's passkeys this device is known to hold. Add is not offered while there are any. */
    val devicePasskeyIds: List<String> = emptyList(),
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
    // What the screen showed last time opens at once; the placeholders are only for a first look with nothing cached.
    private val mutableState =
        MutableStateFlow(
            AccountUiState(
                load = repository.cachedAccount()?.toLoaded() ?: AccountLoad.Loading,
                devicePasskeyIds = repository.devicePasskeyIds(),
            ),
        )
    val state: StateFlow<AccountUiState> = mutableState.asStateFlow()
    private var job: Job? = null
    private var awaitingStepUp: (suspend () -> AuthResult<*>)? = null

    // Set once the page is on its way to a provider's site: it stays busy until it leaves.
    private var leaving = false

    /**
     * Reads the page. With something already showing, it is read again in the background, with no placeholders. A
     * [maxAge] reuses a read that is not older, such as the one Profile just made. Without it, the page always reads.
     */
    fun load(maxAge: Duration? = null) = loadAccount(showPlaceholders = state.value.load !is AccountLoad.Loaded, maxAge)

    /**
     * Reads the page again because a person asked (Try again). Unlike [load], it may refresh the session during the
     * short pause after a failed refresh, though never while the server asked to wait (see [PersonAsked]). It does
     * nothing while a read is running: that read gives the answer.
     */
    fun reload() {
        if (job?.isActive == true) return
        loadAccount(showPlaceholders = state.value.load !is AccountLoad.Loaded, asked = true)
    }

    private fun loadAccount(
        showPlaceholders: Boolean,
        maxAge: Duration? = null,
        asked: Boolean = false,
    ) {
        job?.cancel()
        job =
            viewModelScope.launch(if (asked) PersonAsked else EmptyCoroutineContext) {
                if (showPlaceholders) mutableState.update { it.copy(load = AccountLoad.Loading) }
                val loaded =
                    when (val result = repository.refreshAccount(maxAge)) {
                        is AuthResult.Success -> result.value.toLoaded()
                        is AuthResult.Failure -> AccountLoad.Failed(result.problem)
                    }
                mutableState.update { current ->
                    val failed = (loaded as? AccountLoad.Failed)?.problem
                    val known = repository.devicePasskeyIds()
                    when {
                        failed == AuthProblem.SessionEnded -> current.copy(load = loaded, signedOut = true)
                        // A background reload that fails keeps the page that is showing and says so.
                        failed != null && !showPlaceholders -> current.copy(problem = failed)
                        else -> current.copy(load = loaded, devicePasskeyIds = known)
                    }
                }
            }
    }

    private fun AccountSnapshot.toLoaded() = AccountLoad.Loaded(account, sessions, passkeys, passkeysUnread)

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

    /**
     * Browsers: sends the page to [provider] to connect it, and back to [returnTo] with the result in the address (see
     * [showLinkReturn]). The page stays busy once it is on its way. A step-up demand opens the step-up first and sends
     * the page after it.
     */
    fun linkInBrowser(
        provider: NativeProvider,
        returnTo: String,
        redirect: (String) -> Unit,
    ) = change(reload = false) {
        repository.webLinkUrl(provider, returnTo).also { result ->
            if (result is AuthResult.Success) {
                leaving = true
                redirect(result.value)
            }
        }
    }

    /**
     * The browser showed this page again from its cache, such as after Back from the provider's page: it never left,
     * so the page takes actions again.
     */
    fun pageRestored() {
        if (!leaving) return
        leaving = false
        awaitingStepUp = null
        mutableState.update { it.copy(busy = false) }
    }

    /** Shows how the connect in the browser ended: a notice, or the problem. Declining at the provider says nothing. */
    fun showLinkReturn(marker: BrowserAuthReturn.AccountReturn) {
        mutableState.update {
            when (marker) {
                is BrowserAuthReturn.AccountReturn.Linked -> it.copy(notice = AccountNotice.ProviderConnected)
                is BrowserAuthReturn.AccountReturn.LinkFailed ->
                    it.copy(problem = marker.problem.takeIf { problem -> problem != AuthProblem.Cancelled })
            }
        }
    }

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

    /**
     * Adds a passkey. The row says "Opening" while the options come and the device's sheet is open, then "Saving" until
     * the backend has verified it. The new passkey joins the list at once, without reading the page again. A second
     * press while one runs does nothing.
     */
    fun addPasskey(create: suspend (String) -> String) {
        if (state.value.busy) return
        mutableState.update { it.copy(passkeyStep = PasskeyStep.Opening) }
        change(reload = false) {
            try {
                // Again after a step-up, which runs this once more.
                setPasskeyStep(PasskeyStep.Opening)
                val saving: suspend (String) -> String = { options ->
                    create(options).also { setPasskeyStep(PasskeyStep.Saving) }
                }
                repository.addPasskey(saving, name = null).also { result ->
                    when {
                        result is AuthResult.Success -> insertPasskey(result.value)
                        result is AuthResult.Failure && result.problem == AuthProblem.PasskeyExists -> {
                            // The device holds one of the account's passkeys, and the platform does not say which.
                            val listed = (state.value.load as? AccountLoad.Loaded)?.passkeys.orEmpty()
                            repository.rememberDevicePasskeys(listed.map { it.id })
                            syncDevicePasskeys()
                        }
                    }
                }
            } finally {
                setPasskeyStep(PasskeyStep.Idle)
            }
        }
    }

    private fun setPasskeyStep(step: PasskeyStep) {
        mutableState.update { it.copy(passkeyStep = step) }
    }

    private fun syncDevicePasskeys() {
        val known = repository.devicePasskeyIds()
        mutableState.update { it.copy(devicePasskeyIds = known) }
    }

    private fun insertPasskey(passkey: Passkey) {
        fun List<Passkey>.withNew() = listOf(passkey) + filterNot { it.id == passkey.id }

        repository.updateCachedAccount { cached ->
            val added = cached.passkeys.none { it.id == passkey.id }
            cached.copy(
                account = cached.account.copy(passkeys = cached.account.passkeys + if (added) 1 else 0),
                passkeys = cached.passkeys.withNew(),
            )
        }
        val known = repository.devicePasskeyIds()
        mutableState.update { current ->
            val load = current.load as? AccountLoad.Loaded ?: return@update current.copy(devicePasskeyIds = known)
            val added = load.passkeys.none { it.id == passkey.id }
            current.copy(
                load =
                    load.copy(
                        account = load.account.copy(passkeys = load.account.passkeys + if (added) 1 else 0),
                        passkeys = load.passkeys.withNew(),
                    ),
                devicePasskeyIds = known,
            )
        }
    }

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
                        else -> result.also { load() }
                    }
            }
        }

    private fun dropSession(id: String) {
        repository.updateCachedAccount { it.copy(sessions = it.sessions.filterNot { session -> session.id == id }) }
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
                if (reload) load()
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
                            is AuthResult.Success -> if (!leaving) load()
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

    /**
     * Runs a person's command, one at a time. It is marked as asked for ([PersonAsked]), so a resubmit during the
     * short pause after a failed refresh tries again. A reload after it is launched on its own and is not marked.
     */
    private fun exclusive(block: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, problem = null, notice = null) }
        viewModelScope.launch(PersonAsked) {
            try {
                block()
            } finally {
                // A page on its way to a provider stays busy, so nothing else starts before it leaves.
                if (!leaving) mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
