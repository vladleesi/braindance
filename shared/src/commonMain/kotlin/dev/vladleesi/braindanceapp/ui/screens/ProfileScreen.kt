// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import Github
import Share
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.BuildKonfig
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.navigation.PageTitle
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_account_manage
import dev.vladleesi.braindanceapp.resources.profile_activity
import dev.vladleesi.braindanceapp.resources.profile_bluesky_handle
import dev.vladleesi.braindanceapp.resources.profile_coming_with_accounts
import dev.vladleesi.braindanceapp.resources.profile_development_status
import dev.vladleesi.braindanceapp.resources.profile_guest
import dev.vladleesi.braindanceapp.resources.profile_guest_description
import dev.vladleesi.braindanceapp.resources.profile_link_bluesky
import dev.vladleesi.braindanceapp.resources.profile_link_discord
import dev.vladleesi.braindanceapp.resources.profile_link_discord_description
import dev.vladleesi.braindanceapp.resources.profile_link_github
import dev.vladleesi.braindanceapp.resources.profile_link_github_description
import dev.vladleesi.braindanceapp.resources.profile_link_reddit
import dev.vladleesi.braindanceapp.resources.profile_link_threads
import dev.vladleesi.braindanceapp.resources.profile_link_x
import dev.vladleesi.braindanceapp.resources.profile_reddit_handle
import dev.vladleesi.braindanceapp.resources.profile_reviews
import dev.vladleesi.braindanceapp.resources.profile_screen_title
import dev.vladleesi.braindanceapp.resources.profile_section_about
import dev.vladleesi.braindanceapp.resources.profile_section_community
import dev.vladleesi.braindanceapp.resources.profile_settings
import dev.vladleesi.braindanceapp.resources.profile_sign_in
import dev.vladleesi.braindanceapp.resources.profile_signed_in
import dev.vladleesi.braindanceapp.resources.profile_social_handle
import dev.vladleesi.braindanceapp.resources.profile_statistics
import dev.vladleesi.braindanceapp.resources.profile_version
import dev.vladleesi.braindanceapp.resources.profile_version_staging
import dev.vladleesi.braindanceapp.system.LocalThemeChoice
import dev.vladleesi.braindanceapp.system.ThemeChoice
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.components.ActionRow
import dev.vladleesi.braindanceapp.ui.components.CommunityLinks
import dev.vladleesi.braindanceapp.ui.components.PageScrollbar
import dev.vladleesi.braindanceapp.ui.components.PreviewProjectLinks
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.UserAvatar
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.profile.AboutCard
import dev.vladleesi.braindanceapp.ui.components.profile.ProfileAppearance
import dev.vladleesi.braindanceapp.ui.components.rememberCommunityLinks
import dev.vladleesi.braindanceapp.ui.components.rememberProjectLinks
import dev.vladleesi.braindanceapp.ui.components.showsShareActions
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.icons.BlueskyLogo
import dev.vladleesi.braindanceapp.ui.style.icons.DiscordLogo
import dev.vladleesi.braindanceapp.ui.style.icons.RedditLogo
import dev.vladleesi.braindanceapp.ui.style.icons.ThreadsLogo
import dev.vladleesi.braindanceapp.ui.style.icons.XLogo
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccount
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccountViewModel
import dev.vladleesi.braindanceapp.utils.designLineHeight
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private const val DESCRIPTION_LINE_HEIGHT = 1.55f

private val AvatarSize = 64.dp
private val AvatarSizeCompact = 56.dp
private val NamePlaceholderWidth = 160.dp
private val NamePlaceholderHeight = 20.dp
private val CommunityTileMinWidth = 240.dp

@Composable
fun ProfileScreen(
    onBackButtonPressed: () -> Unit,
    onSignIn: () -> Unit,
    onManageAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accountViewModel = koinViewModel<ProfileAccountViewModel>()
    val account by accountViewModel.account.collectAsStateWithLifecycle()
    PageTitle(ProfileRoute, stringResource(Res.string.profile_screen_title))
    ProfileContent(
        account = account,
        onSignIn = onSignIn,
        onManageAccount = onManageAccount,
        links = rememberProjectLinks(),
        community = rememberCommunityLinks(),
        versionLabel = versionLabel(koinInject<AppEndpoints>()),
        onBackButtonPressed = onBackButtonPressed,
        theme = LocalThemeChoice.current,
        modifier = modifier,
    )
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

/**
 * Profile: a settings page, so it uses the reading column. Everything is one column at most 720 dp wide, left-aligned
 * to the same grid as the browse pages, so the title and the back button never jump between pages. In order: the Guest
 * account card, Appearance, Community, About.
 */
@Composable
internal fun ProfileContent(
    links: ProjectLinks,
    community: CommunityLinks,
    versionLabel: String,
    onBackButtonPressed: () -> Unit,
    theme: ThemeChoice,
    modifier: Modifier = Modifier,
    account: ProfileAccount = ProfileAccount.Guest,
    onSignIn: () -> Unit = {},
    onManageAccount: () -> Unit = {},
) {
    val gutter = pageGutter()
    val desktop = desktopLayout() != null
    val scrollState = rememberScrollState()
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
            SpacerStatusBarInsets()
            TopAppBar(
                title = stringResource(Res.string.profile_screen_title),
                titleStyle = if (desktop) productType.title else productType.pageTitleMobile,
                tabBarColor = Color.Transparent,
                showBackButton = true,
                backButtonBackgroundColor = control,
                onBackButtonPressed = onBackButtonPressed,
            )
            Column(
                modifier =
                    Modifier
                        .pageColumn(gutter)
                        .widthIn(max = Dimens.readableTextWidth)
                        .padding(top = if (desktop) Dimens.space4 else Dimens.space8, bottom = Dimens.space18),
                verticalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space10 else Dimens.space8),
            ) {
                AccountCard(
                    desktop = desktop,
                    account = account,
                    onSignIn = onSignIn,
                    onManageAccount = onManageAccount,
                )
                ProfileAppearance(mode = theme.mode, onChooseTheme = theme::choose)
                CommunitySection(links = links, community = community, desktop = desktop)
                SectionHeading(stringResource(Res.string.profile_section_about), desktop) {
                    AboutCard(
                        links = links,
                        onOpenReleases = community.openReleases,
                        versionLabel = versionLabel,
                        statusLabel = stringResource(Res.string.profile_development_status),
                    )
                }
            }
        }
        PageScrollbar(scrollState)
    }
}

/**
 * The account card: Guest with Sign in, or the signed-in name with Account and security. Features still to come are
 * outlined tags under it, not a badge on every row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(
    desktop: Boolean,
    account: ProfileAccount,
    onSignIn: () -> Unit,
    onManageAccount: () -> Unit,
) {
    val signedIn = account as? ProfileAccount.SignedIn
    val actionLabel =
        stringResource(if (signedIn != null) Res.string.profile_account_manage else Res.string.profile_sign_in)
    val action = if (signedIn != null) onManageAccount else onSignIn
    val upcoming =
        listOf(
            stringResource(Res.string.profile_statistics),
            stringResource(Res.string.profile_activity),
            stringResource(Res.string.profile_reviews),
            stringResource(Res.string.profile_settings),
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.large)
                .padding(if (desktop) Dimens.space6 else Dimens.space5),
        verticalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space5 else Dimens.space4),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space4 else Dimens.space3 + Dimens.micro),
        ) {
            UserAvatar(size = if (desktop) AvatarSize else AvatarSizeCompact)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space1)) {
                if (signedIn?.name == null && signedIn?.resolving == true) {
                    // The name is on its way: a bar of the same height, not a generic word that then changes.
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
                        text =
                            signedIn?.name
                                ?: stringResource(
                                    if (signedIn != null) Res.string.profile_signed_in else Res.string.profile_guest,
                                ),
                        style = if (desktop) productType.h2Mobile else productType.h3.copy(fontSize = 18.sp),
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    text =
                        if (signedIn != null) {
                            stringResource(Res.string.profile_signed_in)
                        } else {
                            stringResource(Res.string.profile_guest_description)
                        },
                    style =
                        productType.label.copy(
                            fontWeight = FontWeight.Normal,
                            lineHeight = designLineHeight(DESCRIPTION_LINE_HEIGHT),
                        ),
                    color = textMuted,
                )
            }
        }
        PrimaryButton(
            text = actionLabel,
            onClick = action,
            modifier = if (desktop) Modifier else Modifier.fillMaxWidth().padding(end = Dimens.space2),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            Box(Modifier.fillMaxWidth().height(Dimens.one).background(divider))
            Spacer(Modifier.height(Dimens.space2))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.profile_coming_with_accounts),
                    style = productType.meta.copy(fontWeight = FontWeight.Normal),
                    color = textMuted,
                    modifier = Modifier.padding(end = Dimens.space1),
                )
                upcoming.forEach { label -> key(label) { Tag(text = label) } }
            }
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    desktop: Boolean,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space4 else Dimens.space3 + Dimens.micro)) {
        Text(
            text = title,
            style = if (desktop) productType.h2 else productType.h2Mobile,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/**
 * Ways to support and follow the project; every row but sharing opens a page outside the app. A wide page shows them as
 * tiles in as many columns as fit; a phone lists them as plain rows. Sharing is left out of the Web desktop layout.
 */
@Composable
private fun CommunitySection(
    links: ProjectLinks,
    community: CommunityLinks,
    desktop: Boolean,
) {
    val handle = stringResource(Res.string.profile_social_handle)
    val entries =
        listOf(
            CommunityEntry(
                stringResource(Res.string.profile_link_discord),
                stringResource(Res.string.profile_link_discord_description),
                DiscordLogo,
                community.openDiscord,
            ),
            CommunityEntry(
                stringResource(Res.string.profile_link_reddit),
                stringResource(Res.string.profile_reddit_handle),
                RedditLogo,
                community.openReddit,
            ),
            CommunityEntry(stringResource(Res.string.profile_link_x), handle, XLogo, community.openX),
            CommunityEntry(
                stringResource(Res.string.profile_link_bluesky),
                stringResource(Res.string.profile_bluesky_handle),
                BlueskyLogo,
                community.openBluesky,
            ),
            CommunityEntry(stringResource(Res.string.profile_link_threads), handle, ThreadsLogo, community.openThreads),
            CommunityEntry(
                stringResource(Res.string.profile_link_github),
                stringResource(Res.string.profile_link_github_description),
                Github,
                links.openRepository,
            ),
        ) +
            if (showsShareActions()) {
                listOf(CommunityEntry(stringResource(links.shareLabel), null, Share, links.share, external = false))
            } else {
                emptyList()
            }
    SectionHeading(stringResource(Res.string.profile_section_community), desktop) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns =
                if (desktop) {
                    ((maxWidth + Dimens.space3) / (CommunityTileMinWidth + Dimens.space3))
                        .toInt()
                        .coerceAtLeast(
                            1,
                        )
                } else {
                    1
                }
            // Desktop tiles are cards of their own; on a phone the rows share one surface card, like About.
            Column(
                modifier =
                    if (desktop) {
                        Modifier
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .background(surface, CornerShapes.large)
                            .padding(vertical = Dimens.space2)
                    },
                verticalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space3 else Dimens.micro),
            ) {
                entries.chunked(columns).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
                        line.forEach { entry ->
                            ActionRow(
                                title = entry.title,
                                supportingText = entry.supportingText,
                                icon = entry.icon,
                                onClick = entry.onClick,
                                external = entry.external,
                                filled = desktop,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private class CommunityEntry(
    val title: String,
    val supportingText: String?,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val external: Boolean = true,
)

private val PreviewCommunity =
    CommunityLinks(
        openThreads = {},
        openX = {},
        openBluesky = {},
        openReddit = {},
        openDiscord = {},
        openReleases = {},
    )

@Preview(name = "Profile", widthDp = 390, heightDp = 1200)
@Composable
internal fun ProfileScreenPreview() {
    BraindanceTheme {
        ProfileContent(
            links = PreviewProjectLinks,
            community = PreviewCommunity,
            versionLabel = "Version 1.0.0",
            onBackButtonPressed = {},
            theme = remember { ThemeChoice(ThemeMode.System) {} },
            modifier = Modifier.background(background),
        )
    }
}
