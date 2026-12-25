// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AccountReadMaxAge
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_RECOVERY_CODE_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_SECRET_LENGTH
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.isProviderSignInUrl
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.account.AccountMethodRow
import dev.vladleesi.braindanceapp.ui.account.AccountPanel
import dev.vladleesi.braindanceapp.ui.account.AccountPasskeys
import dev.vladleesi.braindanceapp.ui.account.AccountRowOptions
import dev.vladleesi.braindanceapp.ui.account.AccountRows
import dev.vladleesi.braindanceapp.ui.account.AccountSecurityRow
import dev.vladleesi.braindanceapp.ui.account.AccountUiState
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.account.keyInGroups
import dev.vladleesi.braindanceapp.ui.account.offersStepUpPasskey
import dev.vladleesi.braindanceapp.ui.account.scannableQrCode
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import kotlin.js.JsExport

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

@JsExport
class SecurityRow internal constructor(
    val kind: SecurityRowKind,
    val on: Boolean,
    val recoveryCodesLeft: Int?,
    val action: SecurityActionKind,
)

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
 * [offersPasskey] to the step-up and [recoveryCodeCount] to new codes. The setup's code and key and the recovery codes
 * are read once through [AccountScreen]'s own calls, never through this state.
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
    val recoveryCodeCount: Int = (panel as? AccountPanel.RecoveryCodes)?.codes?.size ?: 0
}

/** A QR code as a square of [size] modules per side, row by row, true where dark. It has no quiet zone. */
@JsExport
class QrMatrix internal constructor(
    val size: Int,
    val modules: Array<Boolean>,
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

    // Apple is hidden until there is a paid Apple developer team, so even a connected Apple identity is not listed.
    private val rowOptions =
        AccountRowOptions(
            linkableProviders = credentials.nativeProviders + credentials.redirectProviders,
            passkeysSupported = credentials.supportsPasskeys,
            showApple = false,
        )
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<AccountView> = view.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.state)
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

    fun showAddEmail() =
        act {
            if (email()?.action == AccountMethodRow.Action.AddEmail) viewModel.showPanel(AccountPanel.AddEmail(null))
        }

    fun showSetPassword() =
        act {
            when (email()?.action) {
                AccountMethodRow.Action.SetPassword -> viewModel.showPanel(AccountPanel.SetPassword(changing = false))
                AccountMethodRow.Action.ChangePassword -> viewModel.showPanel(AccountPanel.SetPassword(changing = true))
                else -> Unit
            }
        }

    fun showNewRecoveryCodes() =
        act {
            if (security(AccountSecurityRow.Kind.RecoveryCodes) != null) {
                viewModel.showPanel(AccountPanel.ConfirmNewRecoveryCodes)
            }
        }

    fun showDeleteAccount() = act { if (rows() != null) viewModel.showPanel(AccountPanel.ConfirmDelete) }

    /** Sends the page to Google to connect it; it returns to this page with the result. */
    fun connectGoogle() =
        act {
            if (method(AccountMethodRow.Method.Google)?.action != AccountMethodRow.Action.Connect) return@act
            viewModel.linkInBrowser(NativeProvider.Google, ACCOUNT_RETURN) { url ->
                if (url.isProviderSignInUrl()) credentials.redirect(url)
            }
        }

    /** Removes a connected provider. The email row has no such action. */
    fun disconnect(kind: MethodKind) =
        act {
            val row = method(kind.toModel())?.takeIf { it.action == AccountMethodRow.Action.Remove } ?: return@act
            row.identityId?.let(viewModel::unlink)
        }

    fun startAuthenticatorSetup() =
        act { if (authenticatorAction() == AccountSecurityRow.Action.SetUp) viewModel.startAuthenticatorSetup() }

    fun confirmAuthenticator(code: String) =
        act {
            val digits = FieldKind.Code.sanitize(code)
            if (panel() is AccountPanel.AuthenticatorSetup && digits.isCompleteCode()) {
                viewModel.confirmAuthenticator(digits)
            }
        }

    fun turnOffAuthenticator() =
        act { if (authenticatorAction() == AccountSecurityRow.Action.TurnOff) viewModel.turnOffAuthenticator() }

    /** Replaces the recovery codes, once the person confirmed it in its panel. */
    fun newRecoveryCodes() = act { if (panel() == AccountPanel.ConfirmNewRecoveryCodes) viewModel.newRecoveryCodes() }

    fun addPasskey() =
        act {
            if (rows()?.passkeys?.add == AccountPasskeys.Add.Offered) viewModel.addPasskey(credentials::createPasskey)
        }

    fun removePasskey(id: String) =
        act {
            if (rows()
                    ?.passkeys
                    ?.rows
                    .orEmpty()
                    .any { it.id == id }
            ) {
                viewModel.removePasskey(id)
            }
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
            if (stepUp() != null && offersStepUpPasskey(credentials.supportsPasskeys, viewModel.state.value.load)) {
                viewModel.stepUpWithPasskey(credentials::getPasskey)
            }
        }

    fun revokeSession(id: String) =
        act {
            if (rows()?.devices.orEmpty().any { it.id == id && !it.current }) viewModel.revokeSession(id)
        }

    fun signOut() = act { viewModel.signOut() }

    fun signOutEverywhere() = act { viewModel.signOutEverywhere() }

    /** Erases the account once the person ticked that they understand, from its confirmation panel. */
    fun deleteAccount(understood: Boolean) =
        act { if (understood && panel() == AccountPanel.ConfirmDelete) viewModel.deleteAccount() }

    /** The open authenticator setup's code, or null when there is none or its link is not one to scan. */
    fun qrCode(): QrMatrix? =
        setup()?.scannableQrCode()?.let { code ->
            QrMatrix(code.size, Array(code.size * code.size) { index -> code[index % code.size, index / code.size] })
        }

    /** The open authenticator setup's key for typing by hand, in groups of four. */
    fun authenticatorKey(): String? = setup()?.keyInGroups()

    /** The same key as one word, for the clipboard. */
    fun authenticatorKeyToCopy(): String? = setup()?.secret

    /** The new recovery codes while their panel is open. They are shown once. */
    fun recoveryCodes(): Array<String>? = (panel() as? AccountPanel.RecoveryCodes)?.codes?.toTypedArray()

    /** The same codes, one per line, for the clipboard. */
    fun recoveryCodesToCopy(): String? = (panel() as? AccountPanel.RecoveryCodes)?.codes?.joinToString("\n")

    fun dispose() = scope.dispose()

    private fun setup(): AccountPanel.AuthenticatorSetup? = panel() as? AccountPanel.AuthenticatorSetup

    private fun act(block: () -> Unit) {
        if (!scope.disposed) block()
    }

    /** The page's rows as drawn now. A command acts only when they offer it. */
    private fun rows(): AccountRows? = viewModel.rows(viewModel.state.value, rowOptions)

    private fun method(method: AccountMethodRow.Method): AccountMethodRow? =
        rows()?.methods?.firstOrNull { it.method == method }

    private fun email(): AccountMethodRow? = method(AccountMethodRow.Method.Email)

    private fun security(kind: AccountSecurityRow.Kind): AccountSecurityRow? =
        rows()?.security?.firstOrNull { it.kind == kind }

    private fun authenticatorAction(): AccountSecurityRow.Action? =
        security(AccountSecurityRow.Kind.Authenticator)?.action

    private fun panel(): AccountPanel? = viewModel.state.value.panel

    private fun stepUp(): AccountPanel.StepUp? = panel() as? AccountPanel.StepUp

    private fun toView(state: AccountUiState): AccountView =
        AccountView(
            AccountViewInputs(
                state = state,
                rows = viewModel.rows(state, rowOptions),
                stepUpOffersPasskey = offersStepUpPasskey(credentials.supportsPasskeys, state.load),
            ),
        )

    private companion object {
        val ACCOUNT_RETURN = AppPage.Settings(SettingsSection.Security).toWebPath()
    }
}
