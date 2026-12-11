// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.ui.components.CarouselSection
import dev.vladleesi.braindanceapp.ui.components.SectionLink
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState

/** The width of a card whose cover is numbered or labelled, as on Popular right now. */
internal val LabelledCardWidth = 140.dp

/** The width of a card with its title only, as on Most anticipated. */
internal val TitleCardWidth = 118.dp

private const val GAME_CARD_CONTENT_TYPE = "game_card"
private const val PREVIEW_GAME_COUNT = 3

/**
 * One line of covers that scrolls sideways: it never wraps. [showRank] numbers the covers, [showLabel] shows each
 * game's reason or release day, and without either the shelf shows titles only. With a [seeAllRoute] the header links
 * to it, as "See all" for a list or as [sectionLink] says.
 */
@Suppress("LongParameterList")
@Composable
internal fun GamesShelf(
    title: String,
    state: SectionState<GameCardModel>,
    cardWidth: Dp,
    showRank: Boolean,
    showLabel: Boolean,
    onRetry: () -> Unit,
    seeAllRoute: NavKey?,
    onSeeAll: (NavKey) -> Unit,
    onGameClick: (id: Int) -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
    sectionLink: SectionLink = SectionLink.SeeAll,
) {
    val cardModifier = Modifier.width(cardWidth)
    CarouselSection(
        title = title,
        state = state,
        modifier = modifier,
        onRetry = onRetry,
        onSeeAll = seeAllRoute?.let { route -> { onSeeAll(route) } },
        sectionLink = sectionLink,
        horizontalPadding = gutter,
        skeleton = { GameCardSkeleton(showTitle = true, showLabel = showLabel, modifier = cardModifier) },
    ) { games ->
        itemsIndexed(games, key = { _, game -> game.id }, contentType = { _, _ -> GAME_CARD_CONTENT_TYPE }) {
            index,
            game,
            ->
            GameCard(
                card = game,
                onClick = onGameClick,
                showTitle = true,
                showLabel = showLabel,
                rank = if (showRank) index + 1 else null,
                modifier = cardModifier,
            )
        }
    }
}

@Preview(widthDp = 360)
@Composable
internal fun GamesShelfPreview() {
    val games =
        List(PREVIEW_GAME_COUNT) { index ->
            GameCardModel(id = index + 1, title = "Sample game ${index + 1}", backgroundImageUrl = "")
        }
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(vertical = Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            GamesShelf(
                title = "Top games of 2026",
                state = SectionState.Success(games),
                cardWidth = LabelledCardWidth,
                showRank = true,
                showLabel = false,
                onRetry = {},
                seeAllRoute = null,
                onSeeAll = {},
                onGameClick = {},
                gutter = pageGutter(),
            )
            GamesShelf(
                title = "Popular of all time",
                state = SectionState.Loading,
                cardWidth = TitleCardWidth,
                showRank = false,
                showLabel = false,
                onRetry = {},
                seeAllRoute = null,
                onSeeAll = {},
                onGameClick = {},
                gutter = pageGutter(),
            )
        }
    }
}
