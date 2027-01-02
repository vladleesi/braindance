// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.BuildKonfig
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.config.sourceCommit
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_sign_out
import dev.vladleesi.braindanceapp.resources.account_title
import dev.vladleesi.braindanceapp.resources.profile_about_braindance
import dev.vladleesi.braindanceapp.resources.profile_appearance
import dev.vladleesi.braindanceapp.resources.profile_contact_support
import dev.vladleesi.braindanceapp.resources.profile_development_status
import dev.vladleesi.braindanceapp.resources.profile_guest
import dev.vladleesi.braindanceapp.resources.profile_licenses
import dev.vladleesi.braindanceapp.resources.profile_link_bluesky
import dev.vladleesi.braindanceapp.resources.profile_link_discord
import dev.vladleesi.braindanceapp.resources.profile_link_reddit
import dev.vladleesi.braindanceapp.resources.profile_link_threads
import dev.vladleesi.braindanceapp.resources.profile_link_x
import dev.vladleesi.braindanceapp.resources.profile_new_release
import dev.vladleesi.braindanceapp.resources.profile_new_tag
import dev.vladleesi.braindanceapp.resources.profile_privacy_policy
import dev.vladleesi.braindanceapp.resources.profile_roadmap
import dev.vladleesi.braindanceapp.resources.profile_section_about
import dev.vladleesi.braindanceapp.resources.profile_section_community
import dev.vladleesi.braindanceapp.resources.profile_settings
import dev.vladleesi.braindanceapp.resources.profile_sign_in
import dev.vladleesi.braindanceapp.resources.profile_signed_in
import dev.vladleesi.braindanceapp.resources.profile_version
import dev.vladleesi.braindanceapp.resources.profile_version_staging
import dev.vladleesi.braindanceapp.resources.profile_whats_new
import dev.vladleesi.braindanceapp.resources.settings_github
import dev.vladleesi.braindanceapp.resources.settings_guest_description
import dev.vladleesi.braindanceapp.resources.settings_kicker
import dev.vladleesi.braindanceapp.resources.settings_public_profile
import dev.vladleesi.braindanceapp.resources.settings_public_profile_detail
import dev.vladleesi.braindanceapp.resources.settings_security
import dev.vladleesi.braindanceapp.resources.settings_security_detail
import dev.vladleesi.braindanceapp.resources.settings_view_your_profile
import dev.vladleesi.braindanceapp.resources.settings_youtube
import dev.vladleesi.braindanceapp.resources.settings_youtube_detail
import dev.vladleesi.braindanceapp.resources.terms_of_use
import dev.vladleesi.braindanceapp.system.LocalChangelogSeen
import dev.vladleesi.braindanceapp.system.LocalThemeChoice
import dev.vladleesi.braindanceapp.system.ThemeChoice
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.account.SignOutGateDialog
import dev.vladleesi.braindanceapp.ui.auth.AuthPage
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.CommunityLinks
import dev.vladleesi.braindanceapp.ui.components.PreviewProjectLinks
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TagSize
import dev.vladleesi.braindanceapp.ui.components.TagTone
import dev.vladleesi.braindanceapp.ui.components.ThemeSegments
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.rememberCommunityLinks
import dev.vladleesi.braindanceapp.ui.components.rememberProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.icons.Shield
import dev.vladleesi.braindanceapp.ui.style.icons.SignOut
import dev.vladleesi.braindanceapp.ui.style.icons.User
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val AccountAvatarSize = 52.dp
private val GuestAvatarSize = 52.dp
private val MarkSize = 15.dp
private val NamePlaceholderWidth = 160.dp
private val NamePlaceholderHeight = 20.dp
private val CommunityRowHeight = 48.dp
private val PillHeight = 38.dp

/**
 * Settings (WebMSettings, WebMSettingsGuest): who is signed in with the way to their profile, the parts of Settings,
 * the theme, the pages about Braindance, the community, Sign out, and the version. Signed out it starts with the
 * invitation to sign in and has only the theme of the parts. Sign out goes through the account's own flow, which asks
 * first when library changes may not have reached the account.
 */
@Composable
fun SettingsScreen(
    onBackButtonPressed: () -> Unit,
    onSignIn: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSecurity: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenOwnProfile: () -> Unit = onOpenProfile,
) {
    val profileViewModel = koinViewModel<ProfileAccountViewModel>()
    val accountViewModel = koinViewModel<AccountViewModel>()
    val account by profileViewModel.account.collectAsStateWithLifecycle()
    val accountState by accountViewModel.state.collectAsStateWithLifecycle()
    val changelogSeen = LocalChangelogSeen.current
    SettingsContent(
        account = account,
        links = rememberProjectLinks(),
        community = rememberCommunityLinks(),
        versionLabel = versionLabel(koinInject<AppEndpoints>()),
        theme = LocalThemeChoice.current,
        changelogIsNew = changelogSeen.isNew(BuildKonfig.APP_VERSION),
        onChangelogOpened = { changelogSeen.markSeen(BuildKonfig.APP_VERSION) },
        onBackButtonPressed = onBackButtonPressed,
        onSignIn = onSignIn,
        onOpenProfile = onOpenProfile,
        onOpenOwnProfile = onOpenOwnProfile,
        onOpenSecurity = onOpenSecurity,
        onSignOut = accountViewModel::signOut,
        modifier = modifier,
    )
    accountState.signOutGate?.let { gate ->
        SignOutGateDialog(
            gate = gate,
            onTryAgain = accountViewModel::retrySignOutSave,
            onSignOutAnyway = accountViewModel::signOutAnyway,
            onCancel = accountViewModel::cancelSignOut,
        )
    }
}

/** The version, and in staging builds the environment and commit, so testers can name the revision they test. */
@Composable
private fun versionLabel(endpoints: AppEndpoints): String {
    val commit = endpoints.sourceCommit
    return if (endpoints.staging) {
        stringResource(Res.string.profile_version_staging, BuildKonfig.APP_VERSION, commit ?: "local")
    } else {
        stringResource(Res.string.profile_version, BuildKonfig.APP_VERSION)
    }
}

@Suppress("LongParameterList")
@Composable
internal fun SettingsContent(
    links: ProjectLinks,
    community: CommunityLinks,
    versionLabel: String,
    theme: ThemeChoice,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
    account: ProfileAccount = ProfileAccount.Guest,
    changelogIsNew: Boolean = false,
    onChangelogOpened: () -> Unit = {},
    onSignIn: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenOwnProfile: () -> Unit = onOpenProfile,
    onOpenSecurity: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    val signedIn = account as? ProfileAccount.SignedIn
    AuthPage(
        title = stringResource(Res.string.profile_settings),
        kicker = stringResource(Res.string.settings_kicker),
        onBackButtonPressed = onBackButtonPressed,
        modifier = modifier,
        spacing = Dimens.space6,
    ) {
        if (signedIn != null) {
            AccountCard(account = signedIn, onClick = onOpenOwnProfile)
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                SettingsLabel(stringResource(Res.string.account_title))
                SettingsCard {
                    SettingsLinkRow(
                        title = stringResource(Res.string.settings_public_profile),
                        detail = stringResource(Res.string.settings_public_profile_detail),
                        icon = User,
                        onClick = onOpenProfile,
                    )
                    SettingsRowDivider()
                    SettingsLinkRow(
                        title = stringResource(Res.string.settings_security),
                        detail = stringResource(Res.string.settings_security_detail),
                        icon = Shield,
                        onClick = onOpenSecurity,
                    )
                }
            }
        } else {
            GuestCard(onSignIn)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            SettingsLabel(stringResource(Res.string.profile_appearance))
            ThemeSegments(selectedMode = theme.mode, onSelect = theme::choose)
        }
        AboutSection(links, changelogIsNew, onChangelogOpened)
        CommunitySection(links, community)
        if (signedIn != null) {
            TonalButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Regular) {
                Icon(
                    SignOut,
                    contentDescription = null,
                    tint = text,
                    modifier =
                        Modifier.size(Dimens.space5 - Dimens.micro),
                )
                Text(
                    text = stringResource(Res.string.account_sign_out),
                    style = productType.label.copy(fontWeight = FontWeight.Medium),
                    color = text,
                    modifier = Modifier.padding(start = Dimens.space2),
                )
            }
        }
        Text(
            text = "$versionLabel · ${stringResource(Res.string.profile_development_status)}",
            style = productType.meta.copy(fontWeight = FontWeight.Normal),
            color = textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The signed-in account: the initial, the name, and the way to the profile. The name is the label the account gives: a
 * bar of the same height while it is read, and "Signed in" only when it cannot be.
 */
@Composable
private fun AccountCard(
    account: ProfileAccount.SignedIn,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.large)
                .clip(CornerShapes.large)
                .background(surface)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ).padding(Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3 + Dimens.micro),
    ) {
        ProfileAvatar(name = account.name, size = AccountAvatarSize, fontSize = 20.sp)
        Column(modifier = Modifier.weight(1f)) {
            if (account.name == null && account.resolving) {
                Box(
                    Modifier
                        .padding(vertical = Dimens.space1)
                        .width(NamePlaceholderWidth)
                        .height(NamePlaceholderHeight)
                        .clip(CornerShapes.small)
                        .shimmerEffect(),
                )
            } else {
                Text(
                    text = account.name ?: stringResource(Res.string.profile_signed_in),
                    style = productType.h3,
                    color = text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(Res.string.settings_view_your_profile),
                style = productType.meta.copy(fontWeight = FontWeight.Normal),
                color = textMuted,
            )
        }
        SettingsChevron()
    }
}

/** The guest's invitation to sign in. */
@Composable
private fun GuestCard(onSignIn: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.large)
                .padding(Dimens.space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            ProfileAvatar(name = null, size = GuestAvatarSize, fontSize = 20.sp)
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Text(
                    text = stringResource(Res.string.profile_guest),
                    style = productType.h3.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = text,
                    modifier = Modifier.semantics { heading() },
                )
                // WebMSettingsGuest: 14 px on 21, which is two lines beside the 52 dp picture.
                Text(
                    text = stringResource(Res.string.settings_guest_description),
                    style = productType.meta.copy(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal),
                    color = textMuted,
                )
            }
        }
        PrimaryButton(
            text = stringResource(Res.string.profile_sign_in),
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
        )
    }
}

/**
 * The pages about Braindance, then support and the legal pages. About, what's new, and the roadmap are the Web app's
 * pages in the in-app browser, as are the rest, which belong to the site.
 */
@Composable
private fun AboutSection(
    links: ProjectLinks,
    changelogIsNew: Boolean,
    onChangelogOpened: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        SettingsLabel(stringResource(Res.string.profile_section_about))
        SettingsCard {
            SettingsLinkRow(title = stringResource(Res.string.profile_about_braindance), onClick = links.openAbout)
            SettingsRowDivider()
            SettingsLinkRow(
                title = stringResource(Res.string.profile_whats_new),
                onClick = {
                    onChangelogOpened()
                    links.openChangelog()
                },
            ) {
                Text(
                    text = BuildKonfig.APP_VERSION,
                    style = productType.meta.copy(fontWeight = FontWeight.Normal),
                    color = textMuted,
                )
                // WebMSettings pads the tag 4 dp on its right, before the chevron.
                if (changelogIsNew) {
                    Tag(
                        text = stringResource(Res.string.profile_new_tag),
                        tone = TagTone.Yellow,
                        size = TagSize.Small,
                        description = stringResource(Res.string.profile_new_release),
                        modifier = Modifier.padding(end = Dimens.space1),
                    )
                }
                SettingsChevron()
            }
            SettingsRowDivider()
            SettingsLinkRow(title = stringResource(Res.string.profile_roadmap), onClick = links.openRoadmap)
            SettingsRowDivider()
            ExternalRow(stringResource(Res.string.profile_contact_support), links.emailSupport)
            SettingsRowDivider()
            ExternalRow(stringResource(Res.string.profile_privacy_policy), links.openPrivacyPolicy)
            SettingsRowDivider()
            ExternalRow(stringResource(Res.string.terms_of_use), links.openTerms)
            SettingsRowDivider()
            ExternalRow(stringResource(Res.string.profile_licenses), links.openLicenses)
        }
    }
}

@Composable
private fun ExternalRow(
    title: String,
    onClick: () -> Unit,
) {
    SettingsLinkRow(title = title, onClick = onClick) {
        Icon(ArrowUpRight, contentDescription = null, tint = textMuted, modifier = Modifier.size(MarkSize))
    }
}

/** YouTube as a wide row, and the other places as outlined pills. Each opens outside the app. */
@Composable
private fun CommunitySection(
    links: ProjectLinks,
    community: CommunityLinks,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        SettingsLabel(stringResource(Res.string.profile_section_community))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CommunityRowHeight)
                    .clip(CornerShapes.pill)
                    .background(control)
                    .clickable(role = Role.Button, onClick = community.openYoutube)
                    .padding(horizontal = Dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro),
        ) {
            Text(
                text = stringResource(Res.string.settings_youtube),
                style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                color = text,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(Res.string.settings_youtube_detail),
                style = productType.meta.copy(fontWeight = FontWeight.Normal),
                color = textMuted,
            )
            Icon(ArrowUpRight, contentDescription = null, tint = textMuted, modifier = Modifier.size(MarkSize))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            CommunityPill(stringResource(Res.string.profile_link_discord), community.openDiscord)
            CommunityPill(stringResource(Res.string.profile_link_reddit), community.openReddit)
            CommunityPill(stringResource(Res.string.profile_link_x), community.openX)
            CommunityPill(stringResource(Res.string.profile_link_bluesky), community.openBluesky)
            CommunityPill(stringResource(Res.string.profile_link_threads), community.openThreads)
            CommunityPill(stringResource(Res.string.settings_github), links.openRepository)
        }
    }
}

@Composable
private fun CommunityPill(
    name: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .heightIn(min = PillHeight)
                .clip(CornerShapes.pill)
                .border(Dimens.one, line, CornerShapes.pill)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = Dimens.space3 + Dimens.micro),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2 - Dimens.micro),
    ) {
        Text(text = name, style = productType.meta.copy(fontWeight = FontWeight.Medium), color = text)
        Icon(ArrowUpRight, contentDescription = null, tint = textMuted, modifier = Modifier.size(13.dp))
    }
}

private val PreviewCommunity =
    CommunityLinks(
        openYoutube = {},
        openThreads = {},
        openX = {},
        openBluesky = {},
        openReddit = {},
        openDiscord = {},
    )

@Preview(name = "Settings", widthDp = 390, heightDp = 1300)
@Composable
internal fun SettingsScreenPreview() {
    BraindanceTheme {
        SettingsContent(
            account = ProfileAccount.SignedIn(name = "Yellow Comet"),
            links = PreviewProjectLinks,
            community = PreviewCommunity,
            versionLabel = "Version 1.0.0",
            theme = remember { ThemeChoice(ThemeMode.Dark) {} },
            onBackButtonPressed = {},
            modifier = Modifier.background(background),
        )
    }
}

@Preview(name = "Settings, signed out", widthDp = 390, heightDp = 1200)
@Composable
internal fun SettingsGuestPreview() {
    BraindanceTheme {
        SettingsContent(
            links = PreviewProjectLinks,
            community = PreviewCommunity,
            versionLabel = "Version 1.0.0",
            theme = remember { ThemeChoice(ThemeMode.Light) {} },
            onBackButtonPressed = {},
            modifier = Modifier.background(background),
        )
    }
}
