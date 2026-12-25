// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.account.AccountLoad
import dev.vladleesi.braindanceapp.ui.account.AccountNotice
import dev.vladleesi.braindanceapp.ui.account.AccountRows
import dev.vladleesi.braindanceapp.ui.account.AccountUiState
import dev.vladleesi.braindanceapp.ui.account.PasskeyStep
import kotlin.js.JsExport

/**
 * The Account page. Something already loaded shows at once and is read again in the background; a failed background
 * read keeps the page and sets [problem]. [signedOut] means the session ended, here or anywhere else in this page,
 * and the page leaves. It stays true once set, even when someone signs in again.
 *
 * The rows come from the view model's [AccountRows]: this class only gives their kinds a shape the page can read.
 * [passkeyAdd] says what the Passkeys row offers, and [passkeyNote] the hint under it.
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
    val account: AccountInfo? =
        inputs.rows?.let { rows -> inputs.loaded()?.let { AccountInfo(rows.heading, it.account) } }
    val methods: Array<MethodRow> =
        inputs.rows
            ?.methods
            .orEmpty()
            .map { it.toView() }
            .toTypedArray()
    val security: Array<SecurityRow> =
        inputs.rows
            ?.security
            .orEmpty()
            .map { it.toView() }
            .toTypedArray()
    val passkeys: Array<PasskeyRow> =
        inputs.rows
            ?.passkeys
            ?.rows
            .orEmpty()
            .map { it.toView() }
            .toTypedArray()
    val passkeyAdd: PasskeyAddKind =
        inputs.rows
            ?.passkeys
            ?.add
            ?.toView() ?: PasskeyAddKind.Hidden
    val passkeyNote: PasskeyNoteKind? =
        inputs.rows
            ?.passkeys
            ?.note
            ?.toView()
    val passkeyStep: PasskeyStepKind =
        when (inputs.state.passkeyStep) {
            PasskeyStep.Idle -> PasskeyStepKind.Idle
            PasskeyStep.Opening -> PasskeyStepKind.Opening
            PasskeyStep.Saving -> PasskeyStepKind.Saving
        }
    val sessions: Array<DeviceRow> =
        inputs.rows
            ?.devices
            .orEmpty()
            .map { it.toView() }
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
    val signedOut: Boolean = inputs.state.signedOut
}

/**
 * The view model's state and rows, and what this browser can do for the step-up, which the Account view is built from.
 * [rows] are the view model's answer for [state], null until the account is read.
 */
internal class AccountViewInputs(
    val state: AccountUiState,
    val rows: AccountRows?,
    val stepUpOffersPasskey: Boolean,
) {
    fun loaded(): AccountLoad.Loaded? = state.load as? AccountLoad.Loaded
}
