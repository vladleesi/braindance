// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AccountReadMaxAge
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.LinkedIdentity
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_email_added
import dev.vladleesi.braindanceapp.resources.account_load_failed
import dev.vladleesi.braindanceapp.resources.account_loading
import dev.vladleesi.braindanceapp.resources.account_password_saved
import dev.vladleesi.braindanceapp.resources.account_provider_connected
import dev.vladleesi.braindanceapp.resources.account_title
import dev.vladleesi.braindanceapp.resources.auth_try_again
import dev.vladleesi.braindanceapp.ui.auth.AuthBody
import dev.vladleesi.braindanceapp.ui.auth.AuthPage
import dev.vladleesi.braindanceapp.ui.auth.NoticeText
import dev.vladleesi.braindanceapp.ui.auth.ProblemText
import dev.vladleesi.braindanceapp.ui.auth.rememberPlatformCredentials
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TextLineSkeleton
import dev.vladleesi.braindanceapp.ui.components.rememberProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountDeviceRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountHeading
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountLoad
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountMethodRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountNotice
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPasskeyRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPasskeys
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountRowOptions
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountRows
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountSecurityRow
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

@Composable
fun AccountScreen(
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = koinViewModel<AccountViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credentials = rememberPlatformCredentials()
    val links = rememberProjectLinks()
    LaunchedEffect(viewModel) {
        // Profile has just read the account: use that read instead of asking again.
        viewModel.load(maxAge = AccountReadMaxAge)
    }
    LaunchedEffect(state.signedOut) { if (state.signedOut) onBackButtonPressed() }
    val actions = remember(viewModel, credentials, links) { AccountActions(viewModel, credentials, links.emailSupport) }
    AccountContent(
        state = state,
        rows = rememberAccountRows(state, actions.rowOptions, viewModel::rows),
        actions = actions,
        onBackButtonPressed = { if (state.panel != null) viewModel.dismissPanel() else onBackButtonPressed() },
        modifier = modifier,
    )
    state.signOutGate?.let { gate ->
        SignOutGateDialog(
            gate = gate,
            onTryAgain = viewModel::retrySignOutSave,
            onSignOutAnyway = viewModel::signOutAnyway,
            onCancel = viewModel::cancelSignOut,
        )
    }
}

/**
 * The page's rows for [state] and [options], decided again whenever either changes. Rows kept from an older state would
 * list a passkey that was removed or hide one that was added.
 */
@Composable
internal fun rememberAccountRows(
    state: AccountUiState,
    options: AccountRowOptions,
    rowsOf: (AccountUiState, AccountRowOptions) -> AccountRows?,
): AccountRows? = remember(state, options) { rowsOf(state, options) }

@Composable
internal fun AccountContent(
    state: AccountUiState,
    rows: AccountRows?,
    actions: AccountActions,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = actions.viewModel
    val panel = state.panel
    val load = state.load
    val title = stringResource(panel?.title() ?: Res.string.account_title)
    AuthPage(title, onBackButtonPressed, modifier) {
        when {
            panel != null -> Panel(panel, rows?.heading?.label.orEmpty(), state, actions)
            load is AccountLoad.Loading -> AccountSkeleton()
            load is AccountLoad.Failed -> {
                AuthBody(stringResource(Res.string.account_load_failed))
                ProblemText(load.problem)
                PrimaryButton(stringResource(Res.string.auth_try_again), { viewModel?.reload() })
            }
            rows != null -> {
                when (state.notice) {
                    AccountNotice.PasswordSaved -> NoticeText(stringResource(Res.string.account_password_saved))
                    AccountNotice.EmailAdded -> NoticeText(stringResource(Res.string.account_email_added))
                    AccountNotice.ProviderConnected -> NoticeText(stringResource(Res.string.account_provider_connected))
                    null -> Unit
                }
                ProblemText(state.problem)
                AccountHeader(rows.heading)
                MethodsSection(rows.methods, state.busy, actions)
                SecuritySection(rows.security, state.busy, actions)
                PasskeysSection(rows.passkeys, state.busy, actions)
                DevicesSection(rows.devices, state.busy, actions)
                SignOutActions(state.busy, actions)
                DeleteAccountRow(state.busy) { viewModel?.showPanel(AccountPanel.ConfirmDelete) }
            }
        }
    }
}

/** The page's cards while it loads: a heading and a few rows each, shaped like the sections that replace them. */
@Composable
private fun AccountSkeleton() {
    val loadingLabel = stringResource(Res.string.account_loading)
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.space5),
        modifier =
            Modifier.semantics {
                contentDescription = loadingLabel
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.size(SKELETON_AVATAR).clip(CircleShape).shimmerEffect())
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space1), modifier = Modifier.weight(1f)) {
                TextLineSkeleton(productType.h3, widthFraction = SKELETON_NAME_FRACTION)
                TextLineSkeleton(productType.meta, widthFraction = SKELETON_TITLE_FRACTION)
            }
        }
        SKELETON_ROWS.forEach { rows ->
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3), modifier = Modifier.fillMaxWidth()) {
                TextLineSkeleton(productType.h3, widthFraction = SKELETON_TITLE_FRACTION)
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(surface, CornerShapes.large)
                            .padding(Dimens.space5),
                ) {
                    repeat(rows) { TextLineSkeleton(productType.body, widthFraction = SKELETON_ROW_FRACTION) }
                }
            }
        }
    }
}

private val SKELETON_AVATAR = 56.dp
private const val SKELETON_NAME_FRACTION = 0.5f
private const val SKELETON_TITLE_FRACTION = 0.4f
private const val SKELETON_ROW_FRACTION = 0.75f
private const val SKELETON_SECURITY_ROWS = 3

/** Rows in the loading placeholder's cards: sign-in methods, security, devices. */
private val SKELETON_ROWS = listOf(2, SKELETON_SECURITY_ROWS, 2)

@Preview
@Composable
internal fun AccountSkeletonPreview() {
    BraindanceTheme { AccountSkeleton() }
}

@Preview
@Composable
internal fun AccountContentPreview() {
    AccountPreview(AccountUiState(load = PreviewLoaded))
}

@Preview
@Composable
internal fun AccountDeletePreview() {
    AccountPreview(AccountUiState(load = PreviewLoaded, panel = AccountPanel.ConfirmDelete))
}

@Preview
@Composable
internal fun AccountPasswordPreview() {
    AccountPreview(AccountUiState(load = PreviewLoaded, panel = AccountPanel.SetPassword(changing = true)))
}

@Preview
@Composable
internal fun AccountStepUpPreview() {
    AccountPreview(AccountUiState(load = PreviewLoaded, panel = AccountPanel.StepUp(withAuthenticator = true)))
}

@Preview
@Composable
internal fun AccountNewRecoveryCodesPreview() {
    AccountPreview(AccountUiState(load = PreviewLoaded, panel = AccountPanel.ConfirmNewRecoveryCodes))
}

@Composable
private fun AccountPreview(state: AccountUiState) {
    BraindanceTheme {
        AccountContent(
            state = state,
            rows = PreviewRows,
            actions = AccountActions(viewModel = null, credentials = null, emailSupport = {}),
            onBackButtonPressed = {},
        )
    }
}

/** A fixed moment, so a preview draws the same on every day. */
private val PreviewLastUsedAt = Instant.parse("2026-12-05T10:00:00Z")

private val PreviewLoaded =
    AccountLoad.Loaded(
        account =
            Account(
                id = "u",
                displayName = "Player",
                avatarUrl = null,
                identities =
                    listOf(
                        LinkedIdentity("1", IdentityProvider.Email, PREVIEW_ADDRESS, false),
                        LinkedIdentity("2", IdentityProvider.Google, "player@example.com", false),
                    ),
                authenticatorApp = true,
                recoveryCodesLeft = 8,
                passkeys = 1,
                hasPassword = true,
            ),
        sessions =
            listOf(
                DeviceSession("s", "Chrome on macOS", null, "password", PreviewLastUsedAt, current = true),
                DeviceSession("t", "Pixel 9", null, "google", null, current = false),
            ),
        passkeys = listOf(Passkey("p", "Phone", null, null)),
    )

private const val PREVIEW_ADDRESS = "you@example.com"
private val PreviewAddedOn = LocalDate.parse("2026-12-01")
private val PreviewLastActiveOn = LocalDate.parse("2026-12-05")

/** What the preview's account lists, decided here instead of by the view model, which a preview does not have. */
private val PreviewRows =
    AccountRows(
        heading = AccountHeading(label = PREVIEW_ADDRESS, signedInWith = AccountHeading.SignInMethod.Password),
        methods =
            listOf(
                AccountMethodRow(
                    method = AccountMethodRow.Method.Email,
                    title = AccountMethodRow.Title.EmailAndPassword,
                    detail = AccountMethodRow.Detail.Address,
                    address = PREVIEW_ADDRESS,
                    action = AccountMethodRow.Action.ChangePassword,
                    identityId = "1",
                ),
                AccountMethodRow(
                    method = AccountMethodRow.Method.Google,
                    title = AccountMethodRow.Title.Google,
                    detail = AccountMethodRow.Detail.Address,
                    address = "player@example.com",
                    action = AccountMethodRow.Action.Remove,
                    identityId = "2",
                ),
            ),
        security =
            listOf(
                AccountSecurityRow(
                    kind = AccountSecurityRow.Kind.Authenticator,
                    on = true,
                    recoveryCodesLeft = null,
                    action = AccountSecurityRow.Action.TurnOff,
                ),
                AccountSecurityRow(
                    kind = AccountSecurityRow.Kind.RecoveryCodes,
                    on = true,
                    recoveryCodesLeft = 8,
                    action = AccountSecurityRow.Action.NewCodes,
                ),
            ),
        passkeys =
            AccountPasskeys(
                rows =
                    listOf(
                        AccountPasskeyRow(
                            id = "p",
                            name = "Phone",
                            kind = AccountPasskeyRow.Kind.Synced,
                            marksThisDevice = true,
                            addedOn = PreviewAddedOn,
                            lastUsedOn = null,
                        ),
                    ),
                add = AccountPasskeys.Add.Hidden,
                note = null,
            ),
        devices =
            listOf(
                AccountDeviceRow(
                    id = "s",
                    name = "Chrome on macOS",
                    current = true,
                    activeNow = true,
                    lastActiveOn = null,
                ),
                AccountDeviceRow(
                    id = "t",
                    name = "Pixel 9",
                    current = false,
                    activeNow = false,
                    lastActiveOn = PreviewLastActiveOn,
                ),
            ),
    )
