// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_about_braindance
import dev.vladleesi.braindanceapp.resources.profile_contact_support
import dev.vladleesi.braindanceapp.resources.profile_licenses
import dev.vladleesi.braindanceapp.resources.profile_privacy_policy
import dev.vladleesi.braindanceapp.resources.profile_roadmap
import dev.vladleesi.braindanceapp.resources.profile_whats_new
import dev.vladleesi.braindanceapp.resources.terms_of_use
import dev.vladleesi.braindanceapp.ui.components.ActionRow
import dev.vladleesi.braindanceapp.ui.components.BrandWordmark
import dev.vladleesi.braindanceapp.ui.components.DataCredits
import dev.vladleesi.braindanceapp.ui.components.PreviewProjectLinks
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.SUPPORT_EMAIL
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.surface
import org.jetbrains.compose.resources.stringResource

private val WordmarkHeight = 28.dp

/**
 * The About card: the wordmark with the version and the development badge, a hairline, then plain rows for the Web
 * app's About, changelog, and roadmap pages, support, and the legal pages. The data credits follow under the card as a
 * footnote. The rows have no icons, so the card reads as information rather than as another list of destinations.
 */
@Composable
fun AboutCard(
    links: ProjectLinks,
    versionLabel: String,
    statusLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Column(
            modifier = Modifier.fillMaxWidth().background(surface, CornerShapes.large).padding(Dimens.space2),
        ) {
            FlowRow(
                modifier =
                    Modifier.fillMaxWidth().padding(
                        start = Dimens.space4,
                        end = Dimens.space4,
                        top = Dimens.space4,
                        bottom =
                            Dimens.space4 + Dimens.micro,
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                BrandWordmark(echoHeight = WordmarkHeight)
                ProfileVersionStatus(versionLabel = versionLabel, statusLabel = statusLabel, modifier = Modifier)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.space4)
                    .height(Dimens.one)
                    .background(divider),
            ) {}
            Column(Modifier.padding(top = Dimens.space1)) {
                ActionRow(
                    title = stringResource(Res.string.profile_about_braindance),
                    onClick = links.openAbout,
                    minHeight = Dimens.controlLg,
                )
                ActionRow(
                    title = stringResource(Res.string.profile_whats_new),
                    onClick = links.openChangelog,
                    minHeight = Dimens.controlLg,
                )
                ActionRow(
                    title = stringResource(Res.string.profile_roadmap),
                    onClick = links.openRoadmap,
                    minHeight = Dimens.controlLg,
                )
                ActionRow(
                    title = stringResource(Res.string.profile_contact_support),
                    supportingText = SUPPORT_EMAIL,
                    onClick = links.emailSupport,
                    minHeight = Dimens.controlLg,
                )
                ActionRow(
                    title = stringResource(Res.string.profile_privacy_policy),
                    onClick = links.openPrivacyPolicy,
                    minHeight = Dimens.controlLg,
                )
                ActionRow(
                    title = stringResource(Res.string.terms_of_use),
                    onClick = links.openTerms,
                    minHeight = Dimens.controlLg,
                )
                ActionRow(
                    title = stringResource(Res.string.profile_licenses),
                    onClick = links.openLicenses,
                    minHeight = Dimens.controlLg,
                )
            }
        }
        DataCredits(links = links, modifier = Modifier.padding(horizontal = Dimens.space4))
    }
}

@Preview
@Composable
internal fun AboutCardPreview() {
    BraindanceTheme {
        AboutCard(
            links = PreviewProjectLinks,
            versionLabel = "Version 1.0.0",
            statusLabel = "In development",
            modifier = Modifier.padding(Dimens.space4),
        )
    }
}
