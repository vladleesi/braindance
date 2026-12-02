// SPDX-License-Identifier: MPL-2.0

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routeLink
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.home_see_all
import dev.vladleesi.braindanceapp.resources.home_see_all_description
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.components.home.GameCard
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import org.jetbrains.compose.resources.stringResource

// The chevron icon points left; turned around it is the forward arrow.
private const val SEE_ALL_CHEVRON_ROTATION = 180f

// The heading is 16 dp (12 dp on phones) above the covers. The row keeps 4 dp above them so a lifted cover is not cut,
// which the gap makes up for.
private val HeaderToRowGap: Dp
    @Composable get() = if (desktopLayout() == null) Dimens.space2 else Dimens.space3

// A lazy row composes only the skeletons that fit, so one count fills phones and wide windows alike.
private const val SKELETON_COUNT = 8

/**
 * One section as a titled horizontal carousel for narrow layouts. Loading shows [skeleton]s, an error offers
 * [onRetry], and success lays out the items through [content], which adds them with keys and content types. Pointer
 * devices on Web also get previous and next buttons. With [onSeeAll], the header links to the section's full list in
 * every state, so it never shifts the layout when the items arrive. The title, the cards, and any message are inset by
 * [horizontalPadding], usually the page gutter: the row scrolls through it, so cards slide out at the row's edge.
 */
@Suppress("LongParameterList")
@Composable
fun <T> CarouselSection(
    title: String,
    state: SectionState<T>,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = if (desktopLayout() == null) productType.h2Mobile else productType.h2,
    onSeeAll: (() -> Unit)? = null,
    seeAllRoute: NavKey? = null,
    horizontalPadding: Dp = Dimens.space4,
    content: LazyListScope.(items: List<T>) -> Unit,
) {
    Crossfade(targetState = state, modifier = modifier) { target ->
        // Each state has its own list state, so the controls only scroll the row that is on screen; before success
        // it is attached to nothing, and the controls render disabled at their loaded size.
        val listState = rememberLazyListState()
        Column(verticalArrangement = Arrangement.spacedBy(HeaderToRowGap)) {
            CarouselHeader(
                title = title,
                titleStyle = titleStyle,
                listState = listState,
                onSeeAll = onSeeAll,
                seeAllRoute = seeAllRoute,
                horizontalPadding = horizontalPadding,
            )
            when (target) {
                SectionState.Loading ->
                    LazyRow(
                        horizontalArrangement =
                            Arrangement.spacedBy(
                                if (desktopLayout() ==
                                    null
                                ) {
                                    Dimens.space3
                                } else {
                                    Dimens.space4
                                },
                            ),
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
                                Arrangement.spacedBy(
                                    if (desktopLayout() ==
                                        null
                                    ) {
                                        Dimens.space3
                                    } else {
                                        Dimens.space4
                                    },
                                ),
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

@Suppress("LongParameterList")
@Composable
private fun CarouselHeader(
    title: String,
    titleStyle: TextStyle,
    listState: LazyListState,
    onSeeAll: (() -> Unit)?,
    seeAllRoute: NavKey?,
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
        HorizontalListControls(listState = listState)
        if (onSeeAll != null) {
            SeeAllButton(sectionTitle = title, onClick = onSeeAll, route = seeAllRoute)
        }
    }
}

/**
 * Opens the full list of the section titled [sectionTitle], at [route] when given, which also makes it a link on the
 * Web (see [routeLink]). It shares the disclosure style, and screen readers name the section it opens.
 */
@Composable
fun SeeAllButton(
    sectionTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    route: NavKey? = null,
) {
    val description = stringResource(Res.string.home_see_all_description, sectionTitle)
    InlineAction(
        label = AnnotatedString(stringResource(Res.string.home_see_all)),
        onClick = onClick,
        modifier =
            modifier
                .then(if (route != null) Modifier.routeLink(route) else Modifier)
                .semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = ChevronLeft,
            contentDescription = null,
            tint = text,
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
                title = "Most Anticipated",
                state = SectionState.Loading,
                onRetry = {},
                skeleton = { GameCardSkeleton(showTitle = false, modifier = Modifier.width(Dimens.gameCardWidth)) },
            ) {}
        }
    }
}
