// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_support_copy
import dev.vladleesi.braindanceapp.resources.profile_support_share
import dev.vladleesi.braindanceapp.resources.share_app_message
import dev.vladleesi.braindanceapp.ui.common.ProjectUrls
import dev.vladleesi.braindanceapp.utils.openExternalUrl
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The public address for questions and problems with the apps; Profile shows it. */
internal const val SUPPORT_EMAIL = ProjectUrls.SUPPORT_EMAIL

// Provider names are brands, so they are not translated; the attribution strings place them in a sentence.
internal const val IGDB_NAME = "IGDB"
internal const val GAMERPOWER_NAME = "GamerPower"

/**
 * The project's promotion actions. [openRepository] opens the GitHub repository; [share] recommends the Braindance
 * Web app with a short message and its link, through the system share sheet where the platform supports it, otherwise
 * by copying the same message. [shareLabel] names whichever of the two [share] does. [openIgdb] and [openGamerPower]
 * open the providers of the game data and the giveaways for the data attributions. [emailSupport] starts an email to
 * [SUPPORT_EMAIL] in the system's mail app. [openAbout], [openChangelog], and [openRoadmap] open the Web app's pages
 * about Braindance in the in-app browser, since the apps do not draw them. Profile and the sidebar also link to the
 * privacy policy, terms and licenses.
 */
@Immutable
@Suppress("LongParameterList")
class ProjectLinks(
    val shareLabel: StringResource,
    val openRepository: () -> Unit,
    val share: () -> Unit,
    val openIgdb: () -> Unit,
    val openGamerPower: () -> Unit,
    val emailSupport: () -> Unit,
    val openPrivacyPolicy: () -> Unit,
    val openTerms: () -> Unit,
    val openLicenses: () -> Unit,
    val openAbout: () -> Unit,
    val openChangelog: () -> Unit,
    val openRoadmap: () -> Unit,
)

/**
 * Where people follow the project: its YouTube channel, social profiles, subreddit, and Discord community. Each opens
 * outside the app.
 */
@Immutable
data class CommunityLinks(
    val openYoutube: () -> Unit,
    val openThreads: () -> Unit,
    val openX: () -> Unit,
    val openBluesky: () -> Unit,
    val openReddit: () -> Unit,
    val openDiscord: () -> Unit,
)

/** Links that do nothing, for previews. */
internal val PreviewProjectLinks =
    ProjectLinks(
        shareLabel = Res.string.profile_support_share,
        openRepository = {},
        share = {},
        openIgdb = {},
        openGamerPower = {},
        emailSupport = {},
        openPrivacyPolicy = {},
        openTerms = {},
        openLicenses = {},
        openAbout = {},
        openChangelog = {},
        openRoadmap = {},
    )

/** The project actions shared by Profile and the desktop sidebar. */
@Composable
fun rememberProjectLinks(): ProjectLinks {
    val uriHandler = LocalUriHandler.current
    val webOrigin = LocalAppEndpoints.current.webOrigin
    val shareMessage = stringResource(Res.string.share_app_message, "$webOrigin/")

    val shareApp = rememberShareAction(shareMessage)
    val openInAppBrowser = rememberInAppBrowser()

    return remember(uriHandler, shareApp, webOrigin, openInAppBrowser) {
        fun openWebPage(page: AppPage) = openInAppBrowser(webOrigin + page.toWebPath())
        ProjectLinks(
            shareLabel =
                if (shareApp.usesShareSheet) Res.string.profile_support_share else Res.string.profile_support_copy,
            openRepository = { uriHandler.openExternalUrl(ProjectUrls.REPOSITORY) },
            share = { shareApp.share() },
            openIgdb = { uriHandler.openExternalUrl(ProjectUrls.IGDB) },
            openGamerPower = { uriHandler.openExternalUrl(ProjectUrls.GAMERPOWER) },
            emailSupport = { uriHandler.openExternalUrl(ProjectUrls.SUPPORT_MAIL) },
            openPrivacyPolicy = { uriHandler.openExternalUrl(ProjectUrls.PRIVACY_POLICY) },
            openTerms = { uriHandler.openExternalUrl(ProjectUrls.TERMS) },
            openLicenses = { uriHandler.openExternalUrl(ProjectUrls.LICENSES) },
            openAbout = { openWebPage(AppPage.About) },
            openChangelog = { openWebPage(AppPage.Changelog()) },
            openRoadmap = { openWebPage(AppPage.Roadmap) },
        )
    }
}

/** The community links Settings lists. */
@Composable
fun rememberCommunityLinks(): CommunityLinks {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) {
        CommunityLinks(
            openYoutube = { uriHandler.openExternalUrl(ProjectUrls.YOUTUBE) },
            openThreads = { uriHandler.openExternalUrl(ProjectUrls.THREADS) },
            openX = { uriHandler.openExternalUrl(ProjectUrls.X) },
            openBluesky = { uriHandler.openExternalUrl(ProjectUrls.BLUESKY) },
            openReddit = { uriHandler.openExternalUrl(ProjectUrls.REDDIT) },
            openDiscord = { uriHandler.openExternalUrl(ProjectUrls.DISCORD) },
        )
    }
}
