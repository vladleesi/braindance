// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AccountReadMaxAge
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_RECOVERY_CODE_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_SECRET_LENGTH
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.data.auth.isProviderSignInUrl
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountLoad
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountNotice
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.PasskeyStep
import dev.vladleesi.braindanceapp.utils.QrCode
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.js.JsExport
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@JsExport
enum class AccountPhase {
    Loading,
    Ready,

    /** The first read failed; [AccountView.loadProblem] says why. */
    Failed,
}

/** How this device signed in, as the account header says. */
@JsExport
enum class SignInMethodKind {
    Password,
    Google,
    Apple,
    Passkey,
}

@JsExport
enum class MethodKind {
    Email,
    Google,
}

/** The action at the end of a sign-in method's row. */
@JsExport
enum class MethodActionKind {
    AddEmail,
    SetPassword,
    ChangePassword,
    Connect,
    Remove,
}

@JsExport
enum class SecurityRowKind {
    Authenticator,
    RecoveryCodes,
}

@JsExport
enum class SecurityActionKind {
    SetUp,
    TurnOff,
    NewCodes,
}

/** What kind of passkey a row lists. */
@JsExport
enum class PasskeyKindKey {
    SecurityKey,
    Synced,
    ThisDevice,
    DeviceOnly,
}

@JsExport
enum class PasskeyStepKind {
    Idle,

    /** The options are on their way and the browser's sheet is open. */
    Opening,

    /** The backend is checking the new passkey. */
    Saving,
}

@JsExport
enum class AccountNoticeKind {
    PasswordSaved,
    EmailAdded,
    ProviderConnected,
}

/** A focused step that replaces the page until it is done or cancelled. */
@JsExport
enum class AccountPanelKind {
    AuthenticatorSetup,
    RecoveryCodes,
    SetPassword,
    AddEmail,
    ConfirmDelete,
    ConfirmNewRecoveryCodes,
    StepUp,
}

/**
 * Who is signed in. [label] is the account's first address, else its name. [signedInWith] is how this device signed
 * in, when known.
 */
@JsExport
class AccountInfo internal constructor(
    account: Account,
    sessions: List<DeviceSession>,
) {
    val label: String =
        account.identities.firstNotNullOfOrNull { it.email?.takeIf(String::isNotBlank) }
            ?: account.displayName.orEmpty()
    val signedInWith: SignInMethodKind? =
        when (sessions.firstOrNull { it.current }?.method) {
            "password", "email" -> SignInMethodKind.Password
            "google" -> SignInMethodKind.Google
            "apple" -> SignInMethodKind.Apple
            "passkey" -> SignInMethodKind.Passkey
            else -> null
        }
    val authenticatorOn: Boolean = account.authenticatorApp
    val recoveryCodesLeft: Int = account.recoveryCodesLeft
    val hasPassword: Boolean = account.hasPassword
    val passkeyCount: Int = account.passkeys
}

/** A sign-in method. [detail] is the connected address, null when there is none to show. */
@JsExport
class MethodRow internal constructor(
    val kind: MethodKind,
    val connected: Boolean,
    /** For the email row: whether a password is set, which names the row. */
    val hasPassword: Boolean,
    val detail: String?,
    val action: MethodActionKind,
)

@JsExport
class SecurityRow internal constructor(
    val kind: SecurityRowKind,
    val on: Boolean,
    val recoveryCodesLeft: Int?,
    val action: SecurityActionKind,
)

/** A passkey, newest first. Dates are written as "Dec 31, 2026"; [lastUsedOn] is null when it was never used. */
@JsExport
class PasskeyRow internal constructor(
    passkey: Passkey,
    val onThisDevice: Boolean,
) {
    val id: String = passkey.id
    val name: String = passkey.name
    val kind: PasskeyKindKey =
        when {
            passkey.securityKey -> PasskeyKindKey.SecurityKey
            passkey.synced -> PasskeyKindKey.Synced
            onThisDevice -> PasskeyKindKey.ThisDevice
            else -> PasskeyKindKey.DeviceOnly
        }
    val addedOn: String? = passkey.createdAt?.dayLabel()
    val lastUsedOn: String? = passkey.lastUsedAt?.dayLabel()
}

/** A signed-in device, this one first. A null [name] is an unknown device. */
@JsExport
class DeviceRow internal constructor(
    val id: String,
    val name: String?,
    val current: Boolean,
    val activeNow: Boolean,
    val lastActiveOn: String?,
)

/**
 * The open panel. [changing] belongs to the password panel, [codeSentTo] to adding an address, [withAuthenticator] and
 * [offersPasskey] to the step-up, [qrAvailable] to the authenticator setup and [recoveryCodeCount] to new codes. The
 * setup key and the codes are read once through [AccountScreen]'s own calls, never through this state.
 */
@JsExport
class AccountPanelView internal constructor(
    panel: AccountPanel,
    stepUpOffersPasskey: Boolean,
) {
    val kind: AccountPanelKind =
        when (panel) {
            is AccountPanel.AuthenticatorSetup -> AccountPanelKind.AuthenticatorSetup
            is AccountPanel.RecoveryCodes -> AccountPanelKind.RecoveryCodes
            is AccountPanel.SetPassword -> AccountPanelKind.SetPassword
            is AccountPanel.AddEmail -> AccountPanelKind.AddEmail
            AccountPanel.ConfirmDelete -> AccountPanelKind.ConfirmDelete
            AccountPanel.ConfirmNewRecoveryCodes -> AccountPanelKind.ConfirmNewRecoveryCodes
            is AccountPanel.StepUp -> AccountPanelKind.StepUp
        }
    val changing: Boolean = (panel as? AccountPanel.SetPassword)?.changing == true
    val codeSentTo: String? = (panel as? AccountPanel.AddEmail)?.codeSentTo
    val withAuthenticator: Boolean = (panel as? AccountPanel.StepUp)?.withAuthenticator == true
    val offersPasskey: Boolean = panel is AccountPanel.StepUp && stepUpOffersPasskey
    val qrAvailable: Boolean = (panel as? AccountPanel.AuthenticatorSetup)?.otpauthUri?.scannableQrCode() != null
    val recoveryCodeCount: Int = (panel as? AccountPanel.RecoveryCodes)?.codes?.size ?: 0
}

/** A QR code as a square of [size] modules per side, row by row, true where dark. It has no quiet zone. */
@JsExport
class QrMatrix internal constructor(
    val size: Int,
    val modules: Array<Boolean>,
)

/**
 * The Account page. Something already loaded shows at once and is read again in the background; a failed background
 * read keeps the page and sets [problem]. [signedOut] means the session ended, here or anywhere else in this page,
 * and the page leaves. It stays true once set, even when someone signs in again.
 */
@JsExport
class AccountView internal constructor(
    inputs: AccountViewInputs,
) {
    val phase: AccountPhase =
        when (inputs.state.load) {
            AccountLoad.Loading -> AccountPhase.Loading
            is AccountLoad.Loaded -> AccountPhase.Ready
            is AccountLoad.Failed -> AccountPhase.Failed
        }
    val loadProblem: AuthProblemView? = (inputs.state.load as? AccountLoad.Failed)?.problem?.toView()
    val account: AccountInfo? = inputs.loaded()?.let { AccountInfo(it.account, it.sessions) }
    val methods: Array<MethodRow> =
        inputs
            .loaded()
            ?.account
            ?.methodRows(inputs.googleLinkable)
            .orEmpty()
            .toTypedArray()
    val security: Array<SecurityRow> =
        inputs
            .loaded()
            ?.account
            ?.securityRows()
            .orEmpty()
            .toTypedArray()
    val passkeys: Array<PasskeyRow> =
        inputs
            .loaded()
            ?.let { passkeyRows(it.passkeys, inputs.state.devicePasskeyIds) }
            .orEmpty()
            .toTypedArray()

    /** The passkeys could not be read: the list is unknown, not empty, and Try again reads the page. */
    val passkeysUnread: Boolean = inputs.loaded()?.passkeysUnread == true
    val addPasskeyOffered: Boolean = inputs.addPasskeyOffered

    /** No passkey is listed and this browser cannot add one. */
    val passkeysUnsupported: Boolean =
        inputs.loaded()?.let { !it.passkeysUnread && it.passkeys.isEmpty() } == true && !inputs.addPasskeyOffered
    val passkeyStep: PasskeyStepKind =
        when (inputs.state.passkeyStep) {
            PasskeyStep.Idle -> PasskeyStepKind.Idle
            PasskeyStep.Opening -> PasskeyStepKind.Opening
            PasskeyStep.Saving -> PasskeyStepKind.Saving
        }
    val sessions: Array<DeviceRow> =
        inputs
            .loaded()
            ?.sessions
            ?.let(::deviceRows)
            .orEmpty()
            .toTypedArray()
    val panel: AccountPanelView? = inputs.state.panel?.let { AccountPanelView(it, inputs.stepUpOffersPasskey) }
    val busy: Boolean = inputs.state.busy
    val problem: AuthProblemView? = inputs.state.problem?.toView()
    val notice: AccountNoticeKind? =
        when (inputs.state.notice) {
            AccountNotice.PasswordSaved -> AccountNoticeKind.PasswordSaved
            AccountNotice.EmailAdded -> AccountNoticeKind.EmailAdded
            AccountNotice.ProviderConnected -> AccountNoticeKind.ProviderConnected
            null -> null
        }
    val signedOut: Boolean = inputs.state.signedOut || inputs.sessionEnded
}

/** The view model's state and what this browser can do, which the Account view is built from. */
internal class AccountViewInputs(
    val state: AccountUiState,
    val sessionEnded: Boolean,
    val addPasskeyOffered: Boolean,
    val stepUpOffersPasskey: Boolean,
    val googleLinkable: Boolean,
) {
    fun loaded(): AccountLoad.Loaded? = state.load as? AccountLoad.Loaded
}

/**
 * Whether the session an Account page was opened for has ended: signed out, here or anywhere in this page, or replaced
 * by another account's. Once it has, it stays ended, even when someone signs in again. Still reading the session
 * ([AuthState.Unknown]) is not the end of it.
 */
internal class SessionEndLatch {
    private var owner: String? = null

    var ended: Boolean = false
        private set

    fun observe(state: AuthState) {
        when (state) {
            AuthState.Unknown -> Unit
            AuthState.SignedOut -> ended = true
            is AuthState.SignedIn ->
                if (owner == null) {
                    owner = state.userId
                } else if (owner != state.userId) {
                    ended = true
                }
        }
    }
}

/** What the Account view is made of: the view model's state and whether the session ended. */
private data class AccountSource(
    val state: AccountUiState,
    val sessionEnded: Boolean,
)

/**
 * The Account page and its focused steps. One change runs at a time; a command that arrives while one runs, or with
 * input its step would not accept, is ignored. A change that needs a fresh second factor opens the step-up and runs
 * again after it.
 */
@JsExport
class AccountScreen internal constructor(
    repository: AuthRepository,
    linkReturn: BrowserAuthReturn.AccountReturn?,
    private val services: WebServices,
) {
    private val scope = HolderScope()
    private val credentials = services.credentials
    private val viewModel = scope.viewModel("account") { AccountViewModel(repository) }
    private val sessionEnded = MutableStateFlow(false)
    private val view = DerivedView(AccountSource(viewModel.state.value, sessionEnded = false), ::toView)

    val state: Observable<AccountView> = view.observable

    init {
        view.follow(viewModel.viewModelScope, combine(viewModel.state, sessionEnded, ::AccountSource))
        viewModel.viewModelScope.launch { latchWhenSessionEnds(repository.state) }
        linkReturn?.let(viewModel::showLinkReturn)
        viewModel.load(maxAge = AccountReadMaxAge)
        scope.onDispose(services.onPageRestored(viewModel::pageRestored))
    }

    /**
     * Reads the page again because the person asked (Try again). It tries even during the short pause after a failed
     * session refresh, though never while the server asked to wait, and does nothing while a read is running.
     */
    fun reload() = act { viewModel.reload() }

    fun dismissPanel() = act { viewModel.dismissPanel() }

    fun showAddEmail() = act { if (loaded()?.emailIdentity() == null) viewModel.showPanel(AccountPanel.AddEmail(null)) }

    fun showSetPassword() =
        act {
            val account = loaded() ?: return@act
            if (account.emailIdentity() != null) viewModel.showPanel(AccountPanel.SetPassword(account.hasPassword))
        }

    fun showNewRecoveryCodes() =
        act { if (loaded()?.authenticatorApp == true) viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes) }

    fun showDeleteAccount() = act { if (loaded() != null) viewModel.showPanel(AccountPanel.ConfirmDelete) }

    /** Sends the page to Google to connect it; it returns to this page with the result. */
    fun connectGoogle() =
        act {
            if (NativeProvider.Google !in credentials.redirectProviders) return@act
            if (loaded()?.identities?.any { it.provider == IdentityProvider.Google } != false) return@act
            viewModel.linkInBrowser(NativeProvider.Google, ACCOUNT_RETURN) { url ->
                if (url.isProviderSignInUrl()) credentials.redirect(url)
            }
        }

    /** Removes a connected provider. The email row has no such action. */
    fun disconnect(method: MethodKind) =
        act {
            if (method != MethodKind.Google) return@act
            val identity = loaded()?.identities?.firstOrNull { it.provider == IdentityProvider.Google } ?: return@act
            viewModel.unlink(identity.id)
        }

    fun startAuthenticatorSetup() = act { if (loaded()?.authenticatorApp == false) viewModel.startAuthenticatorSetup() }

    fun confirmAuthenticator(code: String) =
        act {
            val digits = FieldKind.Code.sanitize(code)
            if (panel() is AccountPanel.AuthenticatorSetup && digits.isCompleteCode()) {
                viewModel.confirmAuthenticator(digits)
            }
        }

    fun turnOffAuthenticator() = act { if (loaded()?.authenticatorApp == true) viewModel.turnOffAuthenticator() }

    /** Replaces the recovery codes, once the person confirmed it in its panel. */
    fun newRecoveryCodes() = act { if (panel() == AccountPanel.ConfirmNewRecoveryCodes) viewModel.newRecoveryCodes() }

    fun addPasskey() =
        act {
            if (addPasskeyOffered(viewModel.state.value)) viewModel.addPasskey(credentials::createPasskey)
        }

    fun removePasskey(id: String) =
        act {
            val listed = (viewModel.state.value.load as? AccountLoad.Loaded)?.passkeys.orEmpty()
            if (listed.any { it.id == id }) viewModel.removePasskey(id)
        }

    fun setPassword(newPassword: String) =
        act {
            if (panel() is AccountPanel.SetPassword && newPassword.isNotEmpty()) {
                viewModel.setPassword(newPassword.take(MAX_SECRET_LENGTH))
            }
        }

    fun removePassword() =
        act {
            val changing = (panel() as? AccountPanel.SetPassword)?.changing == true
            if (changing) viewModel.removePassword()
        }

    fun addEmailStart(email: String) =
        act {
            val address = email.take(MAX_EMAIL_LENGTH)
            val adding = panel() as? AccountPanel.AddEmail
            if (adding != null && adding.codeSentTo == null && address.isNotBlank()) viewModel.addEmailStart(address)
        }

    fun addEmailVerify(code: String) =
        act {
            val digits = FieldKind.Code.sanitize(code)
            if ((panel() as? AccountPanel.AddEmail)?.codeSentTo != null && digits.isCompleteCode()) {
                viewModel.addEmailVerify(digits)
            }
        }

    fun stepUpWithCode(code: String) =
        act {
            val digits = FieldKind.Code.sanitize(code)
            if (stepUp()?.withAuthenticator == true && digits.isCompleteCode()) viewModel.stepUpWithCode(digits)
        }

    fun stepUpWithRecoveryCode(code: String) =
        act {
            val entered = code.trim().take(MAX_RECOVERY_CODE_LENGTH)
            if (stepUp()?.withAuthenticator == true && entered.isNotBlank()) viewModel.stepUpWithRecoveryCode(entered)
        }

    fun stepUpWithPasskey() =
        act {
            if (stepUp() != null && offersStepUpPasskey(viewModel.state.value)) {
                viewModel.stepUpWithPasskey(credentials::getPasskey)
            }
        }

    fun revokeSession(id: String) =
        act {
            val sessions = (viewModel.state.value.load as? AccountLoad.Loaded)?.sessions.orEmpty()
            if (sessions.any { it.id == id && !it.current }) viewModel.revokeSession(id)
        }

    fun signOut() = act { viewModel.signOut() }

    fun signOutEverywhere() = act { viewModel.signOutEverywhere() }

    /** Erases the account once the person ticked that they understand, from its confirmation panel. */
    fun deleteAccount(understood: Boolean) =
        act { if (understood && panel() == AccountPanel.ConfirmDelete) viewModel.deleteAccount() }

    /** The open authenticator setup's code, or null when there is none or its link is not one to scan. */
    fun qrCode(): QrMatrix? {
        val uri = (panel() as? AccountPanel.AuthenticatorSetup)?.otpauthUri ?: return null
        return uri.scannableQrCode()?.let { code ->
            QrMatrix(code.size, Array(code.size * code.size) { index -> code[index % code.size, index / code.size] })
        }
    }

    /** The open authenticator setup's key for typing by hand, in groups of four. */
    fun authenticatorKey(): String? = authenticatorSetupKey()?.chunked(KEY_GROUP)?.joinToString(" ")

    /** The same key as one word, for the clipboard. */
    fun authenticatorKeyToCopy(): String? = authenticatorSetupKey()

    /** The new recovery codes while their panel is open. They are shown once. */
    fun recoveryCodes(): Array<String>? = (panel() as? AccountPanel.RecoveryCodes)?.codes?.toTypedArray()

    /** The same codes, one per line, for the clipboard. */
    fun recoveryCodesToCopy(): String? = (panel() as? AccountPanel.RecoveryCodes)?.codes?.joinToString("\n")

    fun dispose() = scope.dispose()

    private fun authenticatorSetupKey(): String? = (panel() as? AccountPanel.AuthenticatorSetup)?.secret

    private fun act(block: () -> Unit) {
        if (!scope.disposed) block()
    }

    private fun loaded(): Account? = (viewModel.state.value.load as? AccountLoad.Loaded)?.account

    private fun panel(): AccountPanel? = viewModel.state.value.panel

    private fun stepUp(): AccountPanel.StepUp? = panel() as? AccountPanel.StepUp

    private fun addPasskeyOffered(state: AccountUiState): Boolean {
        val load = state.load as? AccountLoad.Loaded ?: return false
        if (!credentials.supportsPasskeys || load.passkeysUnread) return false
        val listed = load.passkeys.map { it.id }.toSet()
        val deviceHoldsOne = state.devicePasskeyIds.isNotEmpty() && state.devicePasskeyIds.all { it in listed }
        return !deviceHoldsOne
    }

    /** The step-up offers a passkey when the browser can use one and the account is not known to have none. */
    private fun offersStepUpPasskey(state: AccountUiState): Boolean =
        credentials.supportsPasskeys && (state.load as? AccountLoad.Loaded)?.account?.passkeys != 0

    /** Sets [sessionEnded] once the session this page was opened for is gone. See [SessionEndLatch]. */
    private suspend fun latchWhenSessionEnds(states: Flow<AuthState>) {
        val latch = SessionEndLatch()
        states.collect { state ->
            latch.observe(state)
            sessionEnded.value = latch.ended
        }
    }

    private fun toView(source: AccountSource): AccountView =
        AccountView(
            AccountViewInputs(
                state = source.state,
                sessionEnded = source.sessionEnded,
                addPasskeyOffered = addPasskeyOffered(source.state),
                stepUpOffersPasskey = offersStepUpPasskey(source.state),
                googleLinkable = NativeProvider.Google in credentials.redirectProviders,
            ),
        )

    private companion object {
        val ACCOUNT_RETURN = AppPage.Account.toWebPath()
        const val KEY_GROUP = 4
    }
}

private const val OTPAUTH_SCHEME = "otpauth://"

// An authenticator link is about 100 to 200 characters. Anything far longer is not one to draw.
private const val MAX_OTPAUTH_LENGTH = 512

/** The QR code for this authenticator link, or null when it is not an `otpauth://` link of a sensible length. */
internal fun String.scannableQrCode(): QrCode? =
    takeIf { it.startsWith(OTPAUTH_SCHEME) && it.length <= MAX_OTPAUTH_LENGTH }?.let(QrCode::encodeOrNull)

/** A session counts as active right now when it was used within this long. */
private val ActiveNowWindow = 5.minutes

private fun Account.emailIdentity() = identities.firstOrNull { it.provider == IdentityProvider.Email }

/**
 * The email row, then Google when it is connected or this browser can connect it. Apple stays hidden on the web, even
 * when it is connected.
 */
private fun Account.methodRows(googleLinkable: Boolean): List<MethodRow> {
    val email = emailIdentity()
    val google = identities.firstOrNull { it.provider == IdentityProvider.Google }
    return listOfNotNull(
        if (email == null) {
            MethodRow(MethodKind.Email, false, false, null, MethodActionKind.AddEmail)
        } else {
            MethodRow(
                kind = MethodKind.Email,
                connected = true,
                hasPassword = hasPassword,
                detail = email.email,
                action = if (hasPassword) MethodActionKind.ChangePassword else MethodActionKind.SetPassword,
            )
        },
        MethodRow(
            kind = MethodKind.Google,
            connected = google != null,
            hasPassword = false,
            detail = google?.email,
            action = if (google != null) MethodActionKind.Remove else MethodActionKind.Connect,
        ).takeIf { google != null || googleLinkable },
    )
}

private fun Account.securityRows(): List<SecurityRow> =
    listOfNotNull(
        SecurityRow(
            kind = SecurityRowKind.Authenticator,
            on = authenticatorApp,
            recoveryCodesLeft = null,
            action = if (authenticatorApp) SecurityActionKind.TurnOff else SecurityActionKind.SetUp,
        ),
        SecurityRow(SecurityRowKind.RecoveryCodes, true, recoveryCodesLeft, SecurityActionKind.NewCodes)
            .takeIf { authenticatorApp },
    )

private fun passkeyRows(
    passkeys: List<Passkey>,
    deviceIds: List<String>,
): List<PasskeyRow> {
    // With exactly one passkey known to be on this device, its row says so.
    val thisDevice = deviceIds.singleOrNull()
    return passkeys.sortedByDescending { it.createdAt }.map { passkey -> PasskeyRow(passkey, passkey.id == thisDevice) }
}

private fun deviceRows(sessions: List<DeviceSession>): List<DeviceRow> {
    val now = Clock.System.now()
    return sessions.sortedByDescending { it.current }.map { session ->
        val lastUsed = session.lastUsed
        val activeNow = lastUsed != null && now - lastUsed < ActiveNowWindow
        DeviceRow(
            id = session.id,
            name = session.deviceName,
            current = session.current,
            activeNow = activeNow,
            lastActiveOn = lastUsed?.takeUnless { activeNow }?.dayLabel(),
        )
    }
}

private fun Instant.dayLabel(): String = toLocalDateTime(TimeZone.currentSystemDefault()).date.formatShortDate()
