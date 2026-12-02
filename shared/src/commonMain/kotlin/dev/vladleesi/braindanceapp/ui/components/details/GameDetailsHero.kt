// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.system.windowSize
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.SpacerTopBarWithStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.viewmodels.BackdropImage
import dev.vladleesi.braindanceapp.ui.viewmodels.GameBadge
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetails
import dev.vladleesi.braindanceapp.ui.viewmodels.GenreTag
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import dev.vladleesi.braindanceapp.utils.toContentDescription
import dev.vladleesi.braindanceapp.utils.trimHeading

// What Compose adds below a game title, measured against the design.
private val TitleTrimDesktop = 8.dp
private val TitleTrimCompact = 5.dp
private val CompactArtBand = 64.dp
private val CoverWidthExpanded = 204.dp
private val CoverWidthCompact = 112.dp
private val TitleGapExpanded = Dimens.space10
private val HeroDetailsMaxWidth = Dimens.readableTextWidth + Dimens.space12

private const val DESKTOP_ART_ASPECT_RATIO = 3.5f
private const val DESKTOP_ART_MAX_WINDOW_FRACTION = 0.6f

// A phone's title steps down from 28 to 26 sp past this many characters, so a long name wraps in fewer lines.
private const val LONG_TITLE_LENGTH = 32

/** The minimum height for desktop artwork. The cover and details can grow past it. */
internal fun desktopGameHeroMinHeight(
    heroWidth: Dp,
    windowHeight: Dp,
): Dp = minOf(heroWidth / DESKTOP_ART_ASPECT_RATIO, windowHeight * DESKTOP_ART_MAX_WINDOW_FRACTION)

@Composable
private fun Modifier.gameHeroContentLayout(
    heroWidth: Dp,
    windowHeight: Dp,
    hasExpandedArt: Boolean,
): Modifier {
    val minHeight =
        if (hasExpandedArt && desktopLayout() != null) desktopGameHeroMinHeight(heroWidth, windowHeight) else 0.dp
    return pageColumn(pageGutter()).fillMaxWidth().heightIn(min = minHeight)
}

/**
 * The top of the game details screen. It is Ink in both themes: the game's art in full color under an Ink scrim, then
 * the cover (without a trail), the status badge, the title, [relation], the facts, the genre tags, the scores, and the
 * library actions with their coming-soon note. It starts under the top bar and status bar, so the art reaches the top
 * edge.
 *
 * [expanded] is for tablets and wide windows: the cover is poster-sized and everything sits in the column beside it.
 * On phones the cover is small, the facts become a grid under it, and the actions span the width. The hero has no state
 * of its own; [libraryActions] and the callbacks come from the screen. [scrolledPx] moves the art with a parallax as
 * the page scrolls (see [HeroBackdrop]). [relation] goes right under the title, such as the game a remake belongs to.
 * While [loadingRelease], another version's cover, title, facts, and genres are loading: the current ones keep their
 * place as shimmering placeholders of their exact size, so nothing moves until the new ones arrive.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameDetailsHero(
    details: GameDetails,
    expanded: Boolean,
    libraryActions: LibraryActionsState,
    onLibraryStatusChange: (LibraryStatus) -> Unit,
    onGenreClick: ((GenreTag) -> Unit)?,
    modifier: Modifier = Modifier,
    relation: (@Composable () -> Unit)? = null,
    loadingRelease: Boolean = false,
    scrolledPx: () -> Int = { 0 },
) {
    val statusBadges = details.badges.filter { it !is GameBadge.Score }
    val scores = details.badges.filterIsInstance<GameBadge.Score>()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val window = windowSize()
        // Wide layouts pick by the window's width, which the backdrop never exceeds: the file stays the same while the
        // page's width changes with the sidebar.
        val windowWidthPx = with(LocalDensity.current) { window.width.roundToPx() }
        HeroBackdrop(
            imageUrl = details.backdrop?.let { if (expanded) it.wideUrlFor(windowWidthPx) else it.compactUrl },
            modifier = Modifier.matchParentSize(),
            compact = !expanded,
            scrolledPx = scrolledPx,
        )
        // The art spans the whole width; the cover and text line up with the page column below.
        Column(
            modifier = Modifier.gameHeroContentLayout(maxWidth, window.height, expanded && details.backdrop != null),
            verticalArrangement = Arrangement.Bottom,
        ) {
            SpacerTopBarWithStatusBarInsets()
            if (expanded) {
                Spacer(Modifier.height(Dimens.space5))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TitleGapExpanded),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    HeroCover(details, CoverWidthExpanded, loadingRelease)
                    Column(
                        modifier = Modifier.weight(1f, fill = false).widthIn(max = HeroDetailsMaxWidth),
                        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                    ) {
                        GameStatusBadges(statusBadges, placeholder = loadingRelease)
                        HeroTitle(name = details.name, compact = false, placeholder = loadingRelease)
                        relation?.invoke()
                        HeroFacts(
                            releaseDate = details.releaseDate,
                            developer = details.developer,
                            platforms = details.platformNames,
                            compact = false,
                            placeholder = loadingRelease,
                        )
                        if (details.genres.isNotEmpty()) {
                            GenreTags(details.genres, onGenreClick, placeholder = loadingRelease, onHero = true)
                        }
                        FlowRow(
                            modifier = Modifier.padding(top = Dimens.space2),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                            verticalArrangement = Arrangement.spacedBy(Dimens.space6),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            GameScores(scores, compact = false, placeholder = loadingRelease)
                            LibraryActions(libraryActions, fillWidth = false, onStatusChange = onLibraryStatusChange)
                        }
                    }
                }
                Spacer(Modifier.height(Dimens.space12))
            } else {
                // The art band between the back button and the cover: 56 dp, plus the 16 dp gap.
                Spacer(Modifier.height(CompactArtBand))
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        HeroCover(details, CoverWidthCompact, loadingRelease)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                        ) {
                            GameStatusBadges(statusBadges, placeholder = loadingRelease)
                            HeroTitle(name = details.name, compact = true, placeholder = loadingRelease)
                        }
                    }
                    relation?.invoke()
                    HeroFacts(
                        releaseDate = details.releaseDate,
                        developer = details.developer,
                        platforms = details.platformNames,
                        compact = true,
                        placeholder = loadingRelease,
                    )
                    if (details.genres.isNotEmpty()) {
                        GenreTags(details.genres, onGenreClick, placeholder = loadingRelease, onHero = true)
                    }
                    GameScores(scores, compact = true, placeholder = loadingRelease)
                    LibraryActions(libraryActions, fillWidth = true, onStatusChange = onLibraryStatusChange)
                }
                Spacer(Modifier.height(Dimens.space8))
            }
        }
    }
}

/**
 * The cover at the hero's width and the covers' 3:4 ratio. Its size is fixed before the image loads, so nothing
 * moves when it arrives, and the raised neutral shows until then or if it fails to load. A game without a cover
 * keeps the tile, so the column beside it does not jump.
 */
@Composable
private fun HeroCover(
    details: GameDetails,
    width: Dp,
    placeholder: Boolean,
) {
    AsyncImage(
        // Its own memory key: the hero shows the cover at another size than the cards, which would otherwise swap the
        // decoded size in the memory cache back and forth. The download itself is shared with the card's. Keyed by the
        // image, not the page: a game's versions share the page but each has its own cover.
        model =
            rememberCachedImageRequest(
                data = details.coverImageUrl,
                memoryCacheKey = "gdc-${details.coverImageUrl}",
            ),
        contentDescription = details.name.toContentDescription(),
        contentScale = ContentScale.Crop,
        modifier =
            Modifier
                .width(width)
                .aspectRatio(COVER_ASPECT_RATIO)
                .placeholder(visible = placeholder, shape = CornerShapes.small)
                .clip(CornerShapes.small)
                .background(heroControl),
    )
}

/**
 * The game's name as the screen's heading. Names wrap and are never cut: a long name on a phone steps down one size
 * instead.
 */
@Composable
private fun HeroTitle(
    name: String,
    compact: Boolean,
    placeholder: Boolean,
) {
    val style =
        when {
            !compact -> productType.displayLg
            name.length > LONG_TITLE_LENGTH -> productType.longTitleMobile
            else -> productType.titleMobile
        }
    Text(
        text = name,
        style = style,
        color = heroText,
        modifier =
            Modifier
                .trimHeading(bottom = if (compact) TitleTrimCompact else TitleTrimDesktop)
                .semantics { heading() }
                .placeholder(visible = placeholder, shape = CornerShapes.small),
    )
}

private val PreviewDetails =
    GameDetails(
        id = 1,
        name = "A Considerably Long Game Title: The Definitive Edition",
        summary = "",
        storyline = "",
        coverImageUrl = "",
        backdrop = null,
        releaseDate = "Feb 3, 2026",
        platforms = emptyList(),
        platformNames = listOf("PC", "PlayStation 5", "Xbox Series X|S", "Nintendo Switch"),
        developer = "Sample Studio",
        stores = emptyList(),
        genres = listOf(GenreTag(id = 1, name = "Adventure"), GenreTag(id = 2, name = "Role-playing (RPG)")),
    )

@Preview
@Composable
internal fun GameDetailsHeroCompactPreview() {
    BraindanceTheme {
        GameDetailsHero(
            details = PreviewDetails,
            expanded = false,
            libraryActions = LibraryActionsState.Unavailable,
            onLibraryStatusChange = {},
            onGenreClick = null,
        )
    }
}

@Preview(widthDp = 1024)
@Composable
internal fun GameDetailsHeroExpandedPreview() {
    BraindanceTheme {
        GameDetailsHero(
            details =
                PreviewDetails.copy(
                    backdrop = BackdropImage(compactUrl = "", wideUrl = "", hdUrl = "", fullHdUrl = ""),
                    badges = listOf(GameBadge.Status.EarlyAccess),
                ),
            expanded = true,
            libraryActions = LibraryActionsState.Unavailable,
            onLibraryStatusChange = {},
            onGenreClick = null,
        )
    }
}
