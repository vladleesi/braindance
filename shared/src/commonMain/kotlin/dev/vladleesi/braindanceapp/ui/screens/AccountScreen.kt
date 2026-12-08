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
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.navigation.PageTitle
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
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
import dev.vladleesi.braindanceapp.ui.auth.BrowserPageRestoredEffect
import dev.vladleesi.braindanceapp.ui.auth.NoticeText
import dev.vladleesi.braindanceapp.ui.auth.PendingAccountReturn
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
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
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountLoad
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountNotice
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

@Composable
fun AccountScreen(
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = koinViewModel<AccountViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credentials = rememberPlatformCredentials()
    val links = rememberProjectLinks()
    // The page the browser came back to after connecting a provider, read once while the app composed.
    val linkReturn = remember { PendingAccountReturn.take() }
    LaunchedEffect(viewModel) {
        linkReturn?.let(viewModel::showLinkReturn)
        // Profile has just read the account: use that read instead of asking again.
        viewModel.load(maxAge = AccountReadMaxAge)
    }
    LaunchedEffect(state.signedOut) { if (state.signedOut) onBackButtonPressed() }
    BrowserPageRestoredEffect(viewModel::pageRestored)
    PageTitle(AccountRoute, stringResource(Res.string.account_title))
    AccountContent(
        state = state,
        actions =
            remember(
                viewModel,
                credentials,
                links,
            ) { AccountActions(viewModel, credentials, links.emailSupport) },
        onBackButtonPressed = { if (state.panel != null) viewModel.dismissPanel() else onBackButtonPressed() },
        modifier = modifier,
    )
}

/** Where a browser comes back to after connecting a provider. The marker in the address says how it went. */
private const val ACCOUNT_RETURN = "/account"

/** Binds the page to the ViewModel and the platform's credential pieces. */
internal class AccountActions(
    val viewModel: AccountViewModel?,
    val credentials: PlatformCredentials?,
    /** Starts an email to support, for someone who lost the second factor a step-up asks for. */
    val emailSupport: () -> Unit,
) {
    val linkable: Set<NativeProvider> get() = credentials?.let { it.nativeProviders + it.redirectProviders }.orEmpty()
    val passkeys: Boolean get() = credentials?.supportsPasskeys == true

    /** Connects [provider]: with the device's own sign-in sheet where it has one, else through the provider's page. */
    fun link(provider: NativeProvider) {
        val credentials = credentials ?: return
        if (provider in credentials.nativeProviders) {
            viewModel?.link(provider) { nonce -> credentials.credential(provider, nonce) }
        } else if (provider in credentials.redirectProviders) {
            viewModel?.linkInBrowser(provider, ACCOUNT_RETURN, credentials::redirect)
        }
    }

    fun addPasskey() {
        val credentials = credentials ?: return
        viewModel?.addPasskey(credentials::createPasskey)
    }

    fun stepUpWithPasskey() {
        val credentials = credentials ?: return
        viewModel?.stepUpWithPasskey(credentials::getPasskey)
    }
}

@Composable
internal fun AccountContent(
    state: AccountUiState,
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
            panel != null -> Panel(panel, (load as? AccountLoad.Loaded)?.account?.label().orEmpty(), state, actions)
            load is AccountLoad.Loading -> AccountSkeleton()
            load is AccountLoad.Failed -> {
                AuthBody(stringResource(Res.string.account_load_failed))
                ProblemText(load.problem)
                PrimaryButton(stringResource(Res.string.auth_try_again), { viewModel?.load() })
            }
            load is AccountLoad.Loaded -> {
                when (state.notice) {
                    AccountNotice.PasswordSaved -> NoticeText(stringResource(Res.string.account_password_saved))
                    AccountNotice.EmailAdded -> NoticeText(stringResource(Res.string.account_email_added))
                    AccountNotice.ProviderConnected -> NoticeText(stringResource(Res.string.account_provider_connected))
                    null -> Unit
                }
                ProblemText(state.problem)
                AccountHeader(load.account, load.sessions)
                MethodsSection(load.account, state.busy, actions)
                SecuritySection(load.account, state.busy, actions)
                PasskeysSection(
                    load.passkeys,
                    state.busy,
                    actions,
                    state.devicePasskeyIds,
                    state.passkeyStep,
                    load.passkeysUnread,
                )
                DevicesSection(load.sessions, state.busy, actions)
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
            actions = AccountActions(viewModel = null, credentials = null, emailSupport = {}),
            onBackButtonPressed = {},
        )
    }
}

private val PreviewLoaded =
    AccountLoad.Loaded(
        account =
            Account(
                id = "u",
                displayName = "Player",
                avatarUrl = null,
                identities =
                    listOf(
                        LinkedIdentity("1", IdentityProvider.Email, "you@example.com", false),
                        LinkedIdentity("2", IdentityProvider.Google, "player@example.com", false),
                    ),
                authenticatorApp = true,
                recoveryCodesLeft = 8,
                passkeys = 1,
                hasPassword = true,
            ),
        sessions =
            listOf(
                DeviceSession("s", "Chrome on macOS", null, "password", Clock.System.now(), current = true),
                DeviceSession("t", "Pixel 9", null, "google", null, current = false),
            ),
        passkeys = listOf(Passkey("p", "Phone", null, null)),
    )
