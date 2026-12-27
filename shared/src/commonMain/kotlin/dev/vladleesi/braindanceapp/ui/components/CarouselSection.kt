// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import ChevronLeft
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.home_see_all
import dev.vladleesi.braindanceapp.resources.home_see_all_description
import dev.vladleesi.braindanceapp.resources.home_view_all
import dev.vladleesi.braindanceapp.resources.home_view_all_description
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import org.jetbrains.compose.resources.stringResource

// The chevron icon points left; turned around it is the forward arrow.
private const val SEE_ALL_CHEVRON_ROTATION = 180f

// The heading is 12 dp above the covers: the row keeps 4 dp above them, which the gap makes up for.
private val HeaderToRowGap: Dp = Dimens.space2

// A lazy row composes only the skeletons that fit, so one count fills phones and wide windows alike.
private const val SKELETON_COUNT = 8

/** What the link in a section's header says: "See all" opens the section's own list, "View all" another place. */
enum class SectionLink {
    SeeAll,
    ViewAll,
}

/**
 * One section as a titled horizontal carousel for narrow layouts. Loading shows [skeleton]s, an error offers
 * [onRetry], and success lays out the items through [content], which adds them with keys and content types. With
 * [onSeeAll], the header links to the section's full list in every state, so it never shifts the layout when the items
 * arrive. The title, the cards, and any message are inset by
 * [horizontalPadding], usually the page gutter: the row scrolls through it, so cards slide out at the row's edge.
 * [itemSpacing] is the gap between items. [rowState], when given, is the loaded row's scroll state, for items that
 * follow the scrolling, such as a header that stays at the row's start.
 */
@Suppress("LongParameterList")
@Composable
fun <T> CarouselSection(
    title: String,
    state: SectionState<T>,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = productType.h2Mobile,
    onSeeAll: (() -> Unit)? = null,
    sectionLink: SectionLink = SectionLink.SeeAll,
    horizontalPadding: Dp = Dimens.space4,
    itemSpacing: Dp = Dimens.space3,
    rowState: LazyListState? = null,
    content: LazyListScope.(items: List<T>) -> Unit,
) {
    Crossfade(targetState = state, modifier = modifier) { target ->
        // Each state has its own list state. Before success it is attached to nothing.
        val ownListState = rememberLazyListState()
        val listState = rowState ?: ownListState
        Column(verticalArrangement = Arrangement.spacedBy(HeaderToRowGap)) {
            CarouselHeader(
                title = title,
                titleStyle = titleStyle,
                onSeeAll = onSeeAll,
                sectionLink = sectionLink,
                horizontalPadding = horizontalPadding,
            )
            when (target) {
                SectionState.Loading ->
                    LazyRow(
                        horizontalArrangement =
                            Arrangement.spacedBy(itemSpacing),
                        contentPadding =
                            PaddingValues(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = Dimens.space1,
                                bottom = 0.dp,
                            ),
                        userScrollEnabled = false,
                    ) {
                        items(SKELETON_COUNT) { skeleton() }
                    }

                is SectionState.Success ->
                    if (target.items.isEmpty()) {
                        SectionEmpty(modifier = Modifier.padding(horizontal = horizontalPadding))
                    } else {
                        LazyRow(
                            state = listState,
                            horizontalArrangement =
                                Arrangement.spacedBy(itemSpacing),
                            contentPadding =
                                PaddingValues(
                                    start = horizontalPadding,
                                    end = horizontalPadding,
                                    top = Dimens.space1,
                                    bottom = 0.dp,
                                ),
                        ) {
                            content(target.items)
                        }
                    }

                is SectionState.Error ->
                    SectionError(
                        message = target.error.userMessage(),
                        onRetry = onRetry,
                        modifier = Modifier.padding(horizontal = horizontalPadding),
                    )
            }
        }
    }
}

@Composable
private fun CarouselHeader(
    title: String,
    titleStyle: TextStyle,
    onSeeAll: (() -> Unit)?,
    sectionLink: SectionLink,
    horizontalPadding: Dp,
) {
    // The trailing controls carry their own inset for the standard margin; a wider padding adds the difference.
    val seeAllInset = if (onSeeAll == null) 0.dp else Dimens.space1
    val endPadding = seeAllInset + (horizontalPadding - Dimens.space4).coerceAtLeast(0.dp)
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = endPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StaticText(
            text = title,
            style = titleStyle,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = horizontalPadding, end = Dimens.space4)
                    .semantics { heading() },
        )
        if (onSeeAll != null) {
            SeeAllButton(sectionTitle = title, onClick = onSeeAll, sectionLink = sectionLink)
        }
    }
}

/**
 * Opens the full list of the section titled [sectionTitle], or with [SectionLink.ViewAll] the place that shows more of
 * it. It shares the disclosure style, and screen readers name the section it opens.
 */
@Composable
fun SeeAllButton(
    sectionTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sectionLink: SectionLink = SectionLink.SeeAll,
    color: Color = text,
) {
    val viewAll = sectionLink == SectionLink.ViewAll
    val description =
        stringResource(
            if (viewAll) Res.string.home_view_all_description else Res.string.home_see_all_description,
            sectionTitle,
        )
    InlineAction(
        label = AnnotatedString(stringResource(if (viewAll) Res.string.home_view_all else Res.string.home_see_all)),
        onClick = onClick,
        color = color,
        modifier =
            modifier.semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = ChevronLeft,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(Dimens.space4).rotate(SEE_ALL_CHEVRON_ROTATION),
        )
    }
}

@Preview
@Composable
internal fun CarouselSectionPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(vertical = Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            CarouselSection(
                title = "Popular Right Now",
                state =
                    SectionState.Success(
                        listOf(
                            GameCardModel(id = 1, title = "Sample game", backgroundImageUrl = ""),
                            GameCardModel(id = 2, title = "Another game", backgroundImageUrl = ""),
                        ),
                    ),
                onRetry = {},
                skeleton = { GameCardSkeleton(showTitle = true, modifier = Modifier.width(Dimens.gameCardWidth)) },
                onSeeAll = {},
            ) { games ->
                items(games, key = { game -> game.id }) { game ->
                    GameCard(
                        card = game,
                        onClick = {},
                        showTitle = true,
                        modifier = Modifier.width(Dimens.gameCardWidth),
                    )
                }
            }
            CarouselSection<GameCardModel>(
                title = "Releasing this week",
                state = SectionState.Loading,
                onRetry = {},
                skeleton = { GameCardSkeleton(showTitle = true, modifier = Modifier.width(Dimens.gameCardWidth)) },
                onSeeAll = {},
                sectionLink = SectionLink.ViewAll,
            ) {}
            CarouselSection<GameCardModel>(
                title = "Most Anticipated",
                state = SectionState.Loading,
                onRetry = {},
                skeleton = { GameCardSkeleton(showTitle = false, modifier = Modifier.width(Dimens.gameCardWidth)) },
            ) {}
        }
    }
}
