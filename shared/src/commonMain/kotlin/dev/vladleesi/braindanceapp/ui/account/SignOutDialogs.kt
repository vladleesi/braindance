// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LostChanges
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_cancel
import dev.vladleesi.braindanceapp.resources.account_sign_out
import dev.vladleesi.braindanceapp.resources.auth_try_again
import dev.vladleesi.braindanceapp.resources.lost_changes_body
import dev.vladleesi.braindanceapp.resources.lost_changes_close
import dev.vladleesi.braindanceapp.resources.lost_changes_title
import dev.vladleesi.braindanceapp.resources.lost_changes_uncounted_body
import dev.vladleesi.braindanceapp.resources.lost_changes_unreadable_body
import dev.vladleesi.braindanceapp.resources.lost_changes_unreadable_title
import dev.vladleesi.braindanceapp.resources.sign_out_gate_not_saved_body
import dev.vladleesi.braindanceapp.resources.sign_out_gate_not_saved_title
import dev.vladleesi.braindanceapp.resources.sign_out_gate_reason_network
import dev.vladleesi.braindanceapp.resources.sign_out_gate_reason_other
import dev.vladleesi.braindanceapp.resources.sign_out_gate_reason_too_many_requests
import dev.vladleesi.braindanceapp.resources.sign_out_gate_refused_body
import dev.vladleesi.braindanceapp.resources.sign_out_gate_saving_body
import dev.vladleesi.braindanceapp.resources.sign_out_gate_saving_status
import dev.vladleesi.braindanceapp.resources.sign_out_gate_saving_title
import dev.vladleesi.braindanceapp.resources.sign_out_gate_sign_out_anyway
import dev.vladleesi.braindanceapp.resources.sign_out_gate_unchecked_body
import dev.vladleesi.braindanceapp.resources.sign_out_gate_unchecked_title
import dev.vladleesi.braindanceapp.ui.auth.AuthBody
import dev.vladleesi.braindanceapp.ui.components.AppDialog
import dev.vladleesi.braindanceapp.ui.components.DangerButton
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.icons.AlertCircle
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * What the account page asks before it signs out while library changes made on this device may not have reached the
 * account. Each kind of [gate] is its own dialog, read from its title, and so is a refused change, which leaves
 * nothing to send. A retry stays in the dialog that asked for it.
 */
@Composable
internal fun SignOutGateDialog(
    gate: SignOutGate,
    onTryAgain: () -> Unit,
    onSignOutAnyway: () -> Unit,
    onCancel: () -> Unit,
) {
    val wasRefused = gate is SignOutGate.NotSaved && gate.changes == 0
    key(gate::class, wasRefused) {
        when (gate) {
            is SignOutGate.Saving -> SavingDialog(gate.changes, onCancel)
            is SignOutGate.NotSaved ->
                if (wasRefused) {
                    RefusedDialog(onSignOut = onSignOutAnyway, onCancel = onCancel)
                } else {
                    NotSavedDialog(
                        gate = gate,
                        onTryAgain = onTryAgain,
                        onSignOutAnyway = onSignOutAnyway,
                        onCancel = onCancel,
                    )
                }
            is SignOutGate.Unchecked ->
                UncheckedDialog(
                    retrying = gate.retrying,
                    onTryAgain = onTryAgain,
                    onSignOutAnyway = onSignOutAnyway,
                    onCancel = onCancel,
                )
        }
    }
}

@Composable
private fun SavingDialog(
    changes: Int,
    onCancel: () -> Unit,
) {
    AppDialog(
        title = stringResource(Res.string.sign_out_gate_saving_title),
        onDismissRequest = onCancel,
        actions = { CancelButton(onCancel) },
    ) {
        AuthBody(pluralStringResource(Res.plurals.sign_out_gate_saving_body, changes, changes))
        // Plain text, not a live region: on iOS a live region is announced as the dialog appears, over its title.
        Text(
            text = stringResource(Res.string.sign_out_gate_saving_status),
            style = productType.label,
            color = text,
        )
    }
}

@Composable
private fun NotSavedDialog(
    gate: SignOutGate.NotSaved,
    onTryAgain: () -> Unit,
    onSignOutAnyway: () -> Unit,
    onCancel: () -> Unit,
) {
    val retrying = gate.retrying
    val reason =
        when (gate.failure) {
            LibraryFailure.Network -> Res.string.sign_out_gate_reason_network
            LibraryFailure.TooManyRequests -> Res.string.sign_out_gate_reason_too_many_requests
            else -> Res.string.sign_out_gate_reason_other
        }
    AppDialog(
        title = stringResource(Res.string.sign_out_gate_not_saved_title),
        onDismissRequest = onCancel,
        actions = { GateButtons(retrying, onTryAgain, onSignOutAnyway, onCancel) },
    ) {
        AuthBody(pluralStringResource(Res.plurals.sign_out_gate_not_saved_body, gate.changes, gate.changes))
        if (gate.failure == LibraryFailure.ChangeNotSaved) {
            AuthBody(stringResource(Res.string.sign_out_gate_refused_body))
        }
        ReasonLine(reason = stringResource(reason), retrying = retrying)
    }
}

/** The server refused a change, which is gone: nothing is left to send, so there is nothing to try again. */
@Composable
private fun RefusedDialog(
    onSignOut: () -> Unit,
    onCancel: () -> Unit,
) {
    AppDialog(
        title = stringResource(Res.string.lost_changes_unreadable_title),
        onDismissRequest = onCancel,
        actions = {
            PrimaryButton(
                text = stringResource(Res.string.account_sign_out),
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
            )
            CancelButton(onCancel)
        },
    ) {
        AuthBody(stringResource(Res.string.sign_out_gate_refused_body))
    }
}

@Composable
private fun UncheckedDialog(
    retrying: Boolean,
    onTryAgain: () -> Unit,
    onSignOutAnyway: () -> Unit,
    onCancel: () -> Unit,
) {
    AppDialog(
        title = stringResource(Res.string.sign_out_gate_unchecked_title),
        onDismissRequest = onCancel,
        actions = { GateButtons(retrying, onTryAgain, onSignOutAnyway, onCancel) },
    ) {
        AuthBody(stringResource(Res.string.sign_out_gate_unchecked_body))
        // Nothing is said of why until a try was made: then the wait, and if it failed again, the generic reason.
        ReasonLine(
            reason = stringResource(Res.string.sign_out_gate_reason_other),
            retrying = retrying,
            onlyAfterTryAgain = true,
        )
    }
}

/**
 * Why the changes could not be sent, with the alert icon, or "Saving…" while another try runs. It is announced only
 * after the first try again: before that the dialog's own reading says it, and a live region would be read twice. With
 * [onlyAfterTryAgain] it shows nothing before the first try.
 */
@Composable
private fun ReasonLine(
    reason: String,
    retrying: Boolean,
    onlyAfterTryAgain: Boolean = false,
) {
    // Not state: the line reads it in the same pass that sees the first retry, and nothing else depends on it.
    val retried = remember { Retried() }
    if (retrying) retried.once = true
    val announce = retried.once
    if (onlyAfterTryAgain && !announce) return
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        modifier =
            Modifier.fillMaxWidth().semantics {
                if (announce) liveRegion = LiveRegionMode.Polite
            },
    ) {
        if (retrying) {
            Text(text = stringResource(Res.string.sign_out_gate_saving_status), style = productType.label, color = text)
        } else {
            Icon(
                imageVector = AlertCircle,
                contentDescription = null,
                tint = danger,
                modifier = Modifier.padding(top = Dimens.micro).size(REASON_ICON_SIZE),
            )
            Text(text = reason, style = productType.label, color = danger)
        }
    }
}

/** Whether the dialog has ever been asked to try again, which is when its reason starts to be announced. */
private class Retried {
    var once = false
}

@Composable
private fun GateButtons(
    retrying: Boolean,
    onTryAgain: () -> Unit,
    onSignOutAnyway: () -> Unit,
    onCancel: () -> Unit,
) {
    PrimaryButton(
        text = stringResource(Res.string.auth_try_again),
        onClick = onTryAgain,
        loading = retrying,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
    DangerButton(
        text = stringResource(Res.string.sign_out_gate_sign_out_anyway),
        onClick = onSignOutAnyway,
        enabled = !retrying,
        modifier = Modifier.fillMaxWidth(),
    )
    CancelButton(onCancel)
}

@Composable
private fun CancelButton(onCancel: () -> Unit) {
    TonalButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(Res.string.account_cancel), style = productType.label)
    }
}

/**
 * Tells the person that library changes made on this device were lost. A counted loss says how many, and a loss that
 * could not be counted says so without a number, because a number would understate it, and that part decides the text
 * when both are present. A copy that was unreadable while the person was signed in has a title of its own when it is
 * all there is. It says nothing of what was in the changes: no game, no list.
 */
@Composable
internal fun LostChangesDialog(
    lost: LostChanges,
    onClose: () -> Unit,
) {
    val onlyUnreadable = lost.unreadable && lost.count == 0 && !lost.uncounted
    AppDialog(
        title =
            stringResource(
                if (onlyUnreadable) Res.string.lost_changes_unreadable_title else Res.string.lost_changes_title,
            ),
        onDismissRequest = onClose,
        actions = {
            PrimaryButton(
                text = stringResource(Res.string.lost_changes_close),
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
            )
        },
    ) {
        AuthBody(
            when {
                lost.uncounted -> stringResource(Res.string.lost_changes_uncounted_body)
                onlyUnreadable -> stringResource(Res.string.lost_changes_unreadable_body)
                else -> pluralStringResource(Res.plurals.lost_changes_body, lost.count, lost.count)
            },
        )
    }
}

/**
 * Shows [LostChangesDialog] over whatever screen is open while changes were lost, until the person closes it. What was
 * lost belongs to no account: it is what the session's end left behind.
 */
@Composable
internal fun LostChangesHost() {
    val outbox = koinInject<LibraryOutbox>()
    val lost by outbox.lost.collectAsStateWithLifecycle()
    if (lost.any) LostChangesDialog(lost = lost, onClose = outbox::acknowledgeLost)
}

private val REASON_ICON_SIZE = Dimens.space4
private const val PREVIEW_CHANGES = 3

@Preview
@Composable
internal fun SavingDialogPreview() {
    BraindanceTheme { SignOutGateDialog(SignOutGate.Saving(PREVIEW_CHANGES, everywhere = false), {}, {}, {}) }
}

@Preview
@Composable
internal fun SavingDialogLightPreview() {
    BraindanceTheme(darkTheme = false) {
        SignOutGateDialog(SignOutGate.Saving(PREVIEW_CHANGES, everywhere = false), {}, {}, {})
    }
}

@Preview
@Composable
internal fun NotSavedDialogPreview() {
    BraindanceTheme {
        SignOutGateDialog(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false), {}, {}, {})
    }
}

@Preview
@Composable
internal fun NotSavedDialogLightPreview() {
    BraindanceTheme(darkTheme = false) {
        SignOutGateDialog(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false), {}, {}, {})
    }
}

@Preview
@Composable
internal fun NotSavedRetryingDialogPreview() {
    BraindanceTheme {
        SignOutGateDialog(
            SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false, retrying = true),
            {},
            {},
            {},
        )
    }
}

@Preview
@Composable
internal fun NotSavedRetryingDialogLightPreview() {
    BraindanceTheme(darkTheme = false) {
        SignOutGateDialog(
            SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false, retrying = true),
            {},
            {},
            {},
        )
    }
}

@Preview
@Composable
internal fun RefusedDialogPreview() {
    BraindanceTheme {
        SignOutGateDialog(SignOutGate.NotSaved(0, LibraryFailure.Other, everywhere = false), {}, {}, {})
    }
}

@Preview
@Composable
internal fun RefusedDialogLightPreview() {
    BraindanceTheme(darkTheme = false) {
        SignOutGateDialog(SignOutGate.NotSaved(0, LibraryFailure.Other, everywhere = false), {}, {}, {})
    }
}

@Preview
@Composable
internal fun UncheckedDialogPreview() {
    BraindanceTheme { SignOutGateDialog(SignOutGate.Unchecked(everywhere = false), {}, {}, {}) }
}

@Preview
@Composable
internal fun UncheckedDialogLightPreview() {
    BraindanceTheme(darkTheme = false) { SignOutGateDialog(SignOutGate.Unchecked(everywhere = false), {}, {}, {}) }
}

@Preview
@Composable
internal fun LostChangesDialogPreview() {
    BraindanceTheme { LostChangesDialog(lost = LostChanges(count = PREVIEW_CHANGES), onClose = {}) }
}

@Preview
@Composable
internal fun LostChangesDialogLightPreview() {
    BraindanceTheme(darkTheme = false) { LostChangesDialog(lost = LostChanges(count = PREVIEW_CHANGES), onClose = {}) }
}

@Preview
@Composable
internal fun LostChangesUncountedDialogPreview() {
    BraindanceTheme { LostChangesDialog(lost = LostChanges(uncounted = true), onClose = {}) }
}

@Preview
@Composable
internal fun LostChangesUncountedDialogLightPreview() {
    BraindanceTheme(darkTheme = false) { LostChangesDialog(lost = LostChanges(uncounted = true), onClose = {}) }
}
