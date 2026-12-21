// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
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
 * [SUPPORT_EMAIL] in the system's mail app. Profile and the sidebar also link to the privacy policy, terms
 * and licenses.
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
)

/**
 * Where people follow the project: its social profiles, subreddit, Discord community, and GitHub release notes.
 * Each opens its page outside the app.
 */
@Immutable
data class CommunityLinks(
    val openThreads: () -> Unit,
    val openX: () -> Unit,
    val openBluesky: () -> Unit,
    val openReddit: () -> Unit,
    val openDiscord: () -> Unit,
    val openReleases: () -> Unit,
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
    )

/** The project actions shared by Profile and the desktop sidebar. */
@Composable
fun rememberProjectLinks(): ProjectLinks {
    val uriHandler = LocalUriHandler.current
    val shareMessage = stringResource(Res.string.share_app_message, "${LocalAppEndpoints.current.webOrigin}/")

    val shareApp = rememberShareAction(shareMessage)

    return remember(uriHandler, shareApp) {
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
        )
    }
}

/** The community links used by the desktop sidebar. */
@Composable
fun rememberCommunityLinks(): CommunityLinks {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) {
        CommunityLinks(
            openThreads = { uriHandler.openExternalUrl(ProjectUrls.THREADS) },
            openX = { uriHandler.openExternalUrl(ProjectUrls.X) },
            openBluesky = { uriHandler.openExternalUrl(ProjectUrls.BLUESKY) },
            openReddit = { uriHandler.openExternalUrl(ProjectUrls.REDDIT) },
            openDiscord = { uriHandler.openExternalUrl(ProjectUrls.DISCORD) },
            openReleases = { uriHandler.openExternalUrl(ProjectUrls.RELEASES) },
        )
    }
}
