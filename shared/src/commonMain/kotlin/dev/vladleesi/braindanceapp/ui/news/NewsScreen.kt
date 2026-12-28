// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.news

import Rss
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.coming_soon
import dev.vladleesi.braindanceapp.resources.navigation_news
import dev.vladleesi.braindanceapp.resources.news_category_for_you
import dev.vladleesi.braindanceapp.resources.news_category_latest
import dev.vladleesi.braindanceapp.resources.news_category_saved
import dev.vladleesi.braindanceapp.resources.news_feed_description
import dev.vladleesi.braindanceapp.resources.news_feed_title
import dev.vladleesi.braindanceapp.resources.news_kicker
import dev.vladleesi.braindanceapp.resources.news_sources_coming_soon
import dev.vladleesi.braindanceapp.ui.components.ComingSoonAction
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCardMaxWidth
import dev.vladleesi.braindanceapp.ui.components.PlannedChips
import dev.vladleesi.braindanceapp.ui.components.PlannedPage
import dev.vladleesi.braindanceapp.ui.components.PlannedPanel
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import org.jetbrains.compose.resources.stringResource

/** The news feed's preview: the sources to come, its categories, and where the stories will be. */
@Composable
fun NewsScreen(modifier: Modifier) {
    val navigator = LocalNavigator.current
    val sourcesNote = stringResource(Res.string.news_sources_coming_soon)
    val comingSoon = stringResource(Res.string.coming_soon)
    PlannedPage(
        title = stringResource(Res.string.navigation_news),
        kicker = stringResource(Res.string.news_kicker),
        onProfileClick = { navigator.navigate(ProfileRoute) },
        action = { ComingSoonAction(imageVector = Rss, label = sourcesNote) },
        modifier = modifier,
    ) {
        PlannedChips(
            labels =
                listOf(
                    stringResource(Res.string.news_category_for_you),
                    stringResource(Res.string.news_category_latest),
                    stringResource(Res.string.news_category_saved),
                ),
            note = { label -> "$label: $comingSoon" },
        )
        PlannedPanel(
            title = stringResource(Res.string.news_feed_title),
            description = stringResource(Res.string.news_feed_description),
            modifier = Modifier.pageColumn(pageGutter()).widthIn(max = ComingSoonCardMaxWidth),
        )
    }
}
