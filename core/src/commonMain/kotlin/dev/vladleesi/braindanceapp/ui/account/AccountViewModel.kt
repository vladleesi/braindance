// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AccountSnapshot
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.data.auth.PersonAsked
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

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

/**
 * What the person is asked before signing out while library changes made on this device may not have reached the
 * account. It is a dialog over the page, not a panel: the web maps [AccountPanel] exhaustively and never gets a gate.
 */
sealed interface SignOutGate {
    /** Whether the person asked to sign out on every device. */
    val everywhere: Boolean

    /** [changes] are being sent. */
    data class Saving(
        val changes: Int,
        override val everywhere: Boolean,
    ) : SignOutGate

    /**
     * [changes] could not be sent, for [failure]. [retrying] while another attempt runs in the same dialog. A
     * [failure] of [LibraryFailure.ChangeNotSaved] says that another change was refused and dropped besides. No
     * [changes] means one was refused and none is left: there is nothing to try again.
     */
    data class NotSaved(
        val changes: Int,
        val failure: LibraryFailure,
        override val everywhere: Boolean,
        val retrying: Boolean = false,
    ) : SignOutGate

    /** The device's copy of the library could not be checked, so what is pending is not known. */
    data class Unchecked(
        override val everywhere: Boolean,
        val retrying: Boolean = false,
    ) : SignOutGate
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
    /** Set while a sign-out waits for library changes to be sent. Always null on the web. */
    val signOutGate: SignOutGate? = null,
    /** Sign out on all devices is running, which waits for the backend to confirm, so its button shows progress. */
    val signingOutEverywhere: Boolean = false,
)

/**
 * The state of a page whose session is gone. It leaves, and until it does it holds nothing of the account: the
 * details are replaced by the reason, the open step is closed along with the key or codes it shows, and the passkeys
 * this device holds are forgotten, so the exit transition draws none of them.
 */
private fun AccountUiState.sessionEnded() =
    copy(
        load = AccountLoad.Failed(AuthProblem.SessionEnded),
        panel = null,
        devicePasskeyIds = emptyList(),
        signedOut = true,
    )

/**
 * The account page. One change runs at a time. A change the backend refuses for a missing step-up opens [AccountPanel.StepUp]
 * and runs again once the step-up passes, so the person does not repeat it.
 *
 * Signing out first asks [outbox] to send the library changes made on this device, because the copy is deleted with
 * the session. While it does, and while it cannot, [AccountUiState.signOutGate] says so and the page stays busy. The
 * web has no such changes, so there the flush answers at once and the call is made as it always was.
 */
@Suppress("TooManyFunctions")
class AccountViewModel(
    private val repository: AuthRepository,
    private val outbox: LibraryOutbox = LibraryOutbox.None,
    private val clock: Clock = Clock.System,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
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

    /**
     * The page's rows for a [state] the screen is drawing, null until the account is read. It takes the state it was
     * given so a screen never mixes rows of one state with text of another, and it reads the clock and the zone on
     * every call, which makes "Active now" and the day labels right at the moment of drawing.
     */
    fun rows(
        state: AccountUiState,
        options: AccountRowOptions,
    ): AccountRows? = accountRows(state, options, clock.now(), zone())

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
                        failed == AuthProblem.SessionEnded -> current.sessionEnded()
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

    // Sign-out: the gate in front of it and the call behind it

    /** Whether the person asked to sign out on every device, for the sign-out that is waiting on its gate. */
    private var gateEverywhere = false

    /**
     * True from the tap of a gated entry until the gate closes or the call starts. A cancel, an answer that comes late,
     * or a second tap after that has nothing to act on.
     */
    private var signOutActive = false

    /** Grows whenever the gate closes or a flush is asked for, so that an answer of an older flush is for nobody. */
    private var flushToken = 0
    private var flushJob: Job? = null
    private var pendingWatch: Job? = null
    private var sessionWatch: Job? = null

    // After the last property: the collector can run before this constructor returns, and a field declared below it
    // would still be unset then, because the main dispatcher runs it at once.
    init {
        viewModelScope.launch { leaveWhenSessionEnds() }
    }

    fun signOut() = beginSignOut(everywhere = false)

    fun signOutEverywhere() = beginSignOut(everywhere = true)

    /**
     * Asks the outbox to send what is pending, from this tap on. No dialog shows while nothing is pending: it shows
     * once something is, and when the changes cannot be sent.
     */
    private fun beginSignOut(everywhere: Boolean) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, problem = null, notice = null, signingOutEverywhere = everywhere) }
        signOutActive = true
        gateEverywhere = everywhere
        pendingWatch =
            viewModelScope.launch {
                outbox.pending.collect(::onPendingChanged)
            }
        startFlush()
    }

    private fun startFlush() {
        val token = ++flushToken
        flushJob?.cancel()
        flushJob =
            viewModelScope.launch {
                val result = outbox.flush(SIGN_OUT_FLUSH_BOUND)
                if (token == flushToken && signOutActive) onFlushed(result)
            }
    }

    private fun onFlushed(result: FlushResult) {
        when (result) {
            FlushResult.Saved -> runSignOut(forget = false)
            FlushResult.SessionEnded -> sessionGone()
            // The session's end clears the notice of the refused change, so the dialog says it first.
            FlushResult.Refused -> showGate(SignOutGate.NotSaved(0, LibraryFailure.Other, gateEverywhere))
            FlushResult.Unchecked -> showGate(SignOutGate.Unchecked(gateEverywhere))
            // A flush that counts nothing is a saved one. The outbox answers it so, and this keeps the dialog from ever
            // claiming that nothing is waiting to be sent.
            is FlushResult.NotSaved ->
                if (result.pending == 0) {
                    runSignOut(forget = false)
                } else {
                    showGate(SignOutGate.NotSaved(result.pending, result.failure, gateEverywhere))
                }
        }
    }

    private fun showGate(gate: SignOutGate) {
        mutableState.update { it.copy(signOutGate = gate) }
        // From the first dialog on, a session that ends elsewhere closes it. Before that the flush says so itself.
        if (sessionWatch == null) {
            sessionWatch =
                viewModelScope.launch {
                    repository.state.collect { if (it == AuthState.SignedOut) sessionGone() }
                }
        }
    }

    /**
     * The count of changes the dialog shows follows what the outbox holds, and never shows zero: a count that reaches
     * zero is the flush about to answer. A dialog that was waiting on a failure goes on with the sign-out once the
     * changes were sent by someone else, such as the background sync.
     */
    private fun onPendingChanged(count: Int) {
        if (!signOutActive) return
        when (val gate = state.value.signOutGate) {
            null -> if (count > 0) showGate(SignOutGate.Saving(count, gateEverywhere))
            is SignOutGate.Saving -> if (count > 0) setGate(gate.copy(changes = count))
            is SignOutGate.NotSaved -> {
                if (count > 0) setGate(gate.copy(changes = count))
                // Fewer wait. Asking the outbox again settles whether one was refused and, with none left, whether the
                // session is still there and the copy still open.
                if (!gate.retrying && count < gate.changes) startFlush()
            }
            is SignOutGate.Unchecked -> Unit
        }
    }

    private fun setGate(gate: SignOutGate) {
        mutableState.update { if (it.signOutGate == null) it else it.copy(signOutGate = gate) }
    }

    /** Sends the changes once more, in the same dialog, and says so. A try that is already running is not repeated. */
    fun retrySignOutSave() {
        if (!signOutActive) return
        val retrying =
            when (val gate = state.value.signOutGate) {
                is SignOutGate.NotSaved -> if (gate.retrying) null else gate.copy(retrying = true)
                is SignOutGate.Unchecked -> if (gate.retrying) null else gate.copy(retrying = true)
                else -> null
            } ?: return
        setGate(retrying)
        startFlush()
    }

    /** Signs out and drops the changes that could not be sent, without a message afterwards. */
    fun signOutAnyway() {
        if (!signOutActive) return
        val retrying =
            when (val gate = state.value.signOutGate) {
                is SignOutGate.NotSaved -> gate.retrying
                is SignOutGate.Unchecked -> gate.retrying
                else -> return
            }
        if (!retrying) runSignOut(forget = true)
    }

    /** Stops waiting and keeps the session and every change. The sync run that is sending them may still finish. */
    fun cancelSignOut() {
        if (!signOutActive) return
        closeGate()
        mutableState.update { it.copy(signOutGate = null, busy = false, signingOutEverywhere = false) }
    }

    /** The session ended while the gate waited, so there is nothing to sign out of and nothing to ask. */
    private fun sessionGone() {
        if (!signOutActive) return
        closeGate()
        mutableState.update { it.copy(signOutGate = null, busy = false, signingOutEverywhere = false).sessionEnded() }
    }

    /**
     * Leaves the page once the session it was opened for is gone: signed out, or another account signed in, here or in
     * another tab. Reading the stored session is not an end. Once it has ended, the page stays ended, so one account's
     * page never shows to the next.
     */
    private suspend fun leaveWhenSessionEnds() {
        var owner: String? = null
        repository.state.first { auth ->
            when (auth) {
                AuthState.Unknown -> false
                AuthState.SignedOut -> true
                is AuthState.SignedIn -> (owner ?: auth.userId.also { owner = it }) != auth.userId
            }
        }
        if (signOutActive) sessionGone() else mutableState.update { it.sessionEnded() }
    }

    private fun closeGate() {
        signOutActive = false
        flushToken += 1
        flushJob?.cancel()
        pendingWatch?.cancel()
        sessionWatch?.cancel()
        flushJob = null
        pendingWatch = null
        sessionWatch = null
    }

    /**
     * The call behind the gate. With [forget] the outbox drops what it still holds when the session ends and does not
     * count it as lost, and goes back to counting when the call is over, whatever came of it.
     */
    private fun runSignOut(forget: Boolean) {
        // The session that ended while the answer was on its way has no token to log out with.
        if (repository.state.value == AuthState.SignedOut) return sessionGone()
        val everywhere = gateEverywhere
        closeGate()
        mutableState.update { it.copy(signOutGate = null) }
        viewModelScope.launch(PersonAsked) {
            try {
                if (everywhere) {
                    performChange(reload = false, notice = null) { forgetting(forget) { callSignOutEverywhere() } }
                } else {
                    forgetting(forget) { callSignOut() }
                }
            } finally {
                mutableState.update { it.copy(busy = false, signingOutEverywhere = false) }
            }
        }
    }

    private suspend fun callSignOut() {
        repository.signOut()
        mutableState.update { it.sessionEnded() }
    }

    private suspend fun callSignOutEverywhere(): AuthResult<Unit> =
        repository.signOutEverywhere().also {
            if (it is AuthResult.Success) mutableState.update { s -> s.sessionEnded() }
        }

    /**
     * Runs [call], with the outbox told to drop its changes at the session's end when [forget]. It always goes back to
     * counting afterwards, so a call that failed, was cancelled, or asked for a step-up forgets nothing for later.
     */
    private suspend fun <T> forgetting(
        forget: Boolean,
        call: suspend () -> T,
    ): T {
        if (forget) outbox.forgetPendingOnSessionEnd()
        try {
            return call()
        } finally {
            if (forget) outbox.keepCountingPending()
        }
    }

    /** Erases the account and its library, so the changes made on this device are dropped without a gate or a count. */
    fun deleteAccount() =
        change(reload = false) {
            forgetting(forget = true) {
                repository.deleteAccount().also {
                    if (it is AuthResult.Success) {
                        mutableState.update { s -> s.sessionEnded() }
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
    ) = exclusive { performChange(reload, notice, action) }

    private suspend fun performChange(
        reload: Boolean,
        notice: AccountNotice?,
        action: suspend () -> AuthResult<*>,
    ) {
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
                        if (result is AuthResult.Success && notice != null) {
                            mutableState.update { it.copy(notice = notice) }
                        }
                    }
                }
                mutableState.update { it.copy(panel = AccountPanel.StepUp(problem.withAuthenticator), problem = null) }
            }
            AuthProblem.SessionEnded -> mutableState.update { it.sessionEnded() }
            // Cancelled by the person, or another tab holds an account and the page follows it: nothing to show.
            AuthProblem.Cancelled, AuthProblem.AccountChanged -> Unit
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

    private companion object {
        /** How long a sign-out waits for the changes to be sent, from the tap. The server's work is bounded at 5 s. */
        val SIGN_OUT_FLUSH_BOUND = 10.seconds
    }
}
