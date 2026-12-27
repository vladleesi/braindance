// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.news

import Rss
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.navigation_news
import dev.vladleesi.braindanceapp.resources.news_category_for_you
import dev.vladleesi.braindanceapp.resources.news_category_latest
import dev.vladleesi.braindanceapp.resources.news_category_saved
import dev.vladleesi.braindanceapp.resources.news_feed_description
import dev.vladleesi.braindanceapp.resources.news_feed_title
import dev.vladleesi.braindanceapp.resources.news_sources_coming_soon
import dev.vladleesi.braindanceapp.ui.components.ComingSoonAction
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCard
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCardMaxWidth
import dev.vladleesi.braindanceapp.ui.components.PlaceholderChips
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.TopLevelTopAppBar
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.style.Dimens
import org.jetbrains.compose.resources.stringResource

@Composable
fun NewsScreen(modifier: Modifier) {
    val navigator = LocalNavigator.current
    val title = stringResource(Res.string.navigation_news)
    Column(modifier = modifier) {
        SpacerStatusBarInsets()
        TopLevelTopAppBar(
            title = title,
            onProfileClick = { navigator.navigate(ProfileRoute) },
            actions = {
                ComingSoonAction(imageVector = Rss, label = stringResource(Res.string.news_sources_coming_soon))
            },
        )
        Column(
            modifier = Modifier.pageColumn(pageGutter()),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            PlaceholderChips(
                labels =
                    listOf(
                        stringResource(Res.string.news_category_for_you),
                        stringResource(Res.string.news_category_latest),
                        stringResource(Res.string.news_category_saved),
                    ),
            )
            ComingSoonCard(
                title = stringResource(Res.string.news_feed_title),
                description = stringResource(Res.string.news_feed_description),
                maxWidth = ComingSoonCardMaxWidth,
            )
        }
    }
}
