// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.system.windowSize
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.FallbackPlate
import dev.vladleesi.braindanceapp.ui.components.SpacerTopBarWithStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.forAttempt
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.rememberCoverRetries
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import dev.vladleesi.braindanceapp.utils.toContentDescription
import dev.vladleesi.braindanceapp.utils.trimHeading

// What Compose adds below a game title, measured against the design.
private val TitleTrimDesktop = 8.dp
private val TitleTrimCompact = 5.dp
private val HeroInfoMaxWidth = Dimens.readableTextWidth

// The hero's measures come from the hero scaling guide (see [heroScale]). A phone's cover reaches 80 dp up into the
// band, and a wide layout's title block is 16 dp shorter than the cover's reach so a short title keeps its place and
// the shade under it turns to Ink at the band's end.
private val CoverOverlapCompact = 80.dp
private val HeadShorterThanReach = 16.dp

// The shade behind a wide title: 80% Ink at its first line, and Ink 16 dp past its last.
private const val SHADE_AT_FIRST_LINE = 0.8f
private val ShadeBelowTitle = 16.dp
private const val SHADE_REACH = 10_000f
private val TitleTopCompactOverPicture = 88.dp
private val LiftWithoutPictureExpanded = Dimens.space8
private val LiftWithoutPictureCompact = Dimens.space3
private val HeadGapExpanded = 10.dp

// A title steps down one size past this many characters.
private const val LONG_TITLE_LENGTH = 40
private const val TITLE_LINES = 3
private const val TITLE_LINES_LONG_COMPACT = 5

/**
 * The top of the game details screen. It is Ink in both themes. The picture, the game's key art, sits across the top,
 * and the cover reaches up into it. Under the status bar come the status tag, the title, the game this one belongs to
 * ([relation]), the date and developer, the editions ([versions]), your row ([libraryActions]), the platforms and genre
 * tags, and the scores. A game without key art, or whose art cannot be loaded, closes up on plain Ink: the cover does
 * not stand in as the picture. The art reaches the top edge under the status bar and the top bar.
 *
 * [expanded] is for tablets and wide windows: a poster-sized cover with the scores under it, the title block, and
 * everything else in a column beside the cover, with the picture shaded behind them. On phones the cover is small, the
 * title beside it, and the rest runs the page's width. The hero has no state of its own; the callbacks and slots come
 * from the screen. [scrolledPx] moves the picture with a parallax as the page scrolls (see [GameHeroPicture]).
 * While [loadingRelease], another version's cover, title, and strap line are loading: the current ones keep their
 * place as shimmering placeholders of their exact size, so nothing moves until the new ones arrive. The editions and
 * your row never shimmer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameDetailsHero(
    details: GameDetails,
    expanded: Boolean,
    libraryActions: @Composable () -> Unit,
    onGenreClick: ((GenreTag) -> Unit)?,
    modifier: Modifier = Modifier,
    versions: (@Composable () -> Unit)? = null,
    relation: (@Composable () -> Unit)? = null,
    loadingRelease: Boolean = false,
    scrolledPx: () -> Int = { 0 },
) {
    val statusBadges = details.badges.filter { it !is GameBadge.Score }
    val scores = details.badges.filterIsInstance<GameBadge.Score>()
    val info: @Composable () -> Unit = {
        HeroInfo(details, versions, libraryActions, onGenreClick, loadingRelease)
    }
    val scale = heroScale(windowSize(), compact = !expanded)
    val pictureUrl = details.backdrop?.let { if (expanded) it.wideUrlFor(windowWidthPx()) else it.compactUrl }
    val retries = rememberCoverRetries(pictureUrl)
    // Whether the loaded picture fits the band by the guide's rule. Until it has loaded, the hero keeps its place.
    var pictureFits by remember(pictureUrl) { mutableStateOf(true) }
    val hasPicture = pictureUrl != null && !retries.failed && pictureFits
    val pictureHeight = scale.band
    // Ink in both themes: the picture draws over it, and a game without art shows it plain.
    Box(modifier = modifier.fillMaxWidth().background(hero)) {
        if (pictureUrl != null && !retries.failed) {
            GameHeroPicture(
                imageUrl = pictureUrl,
                attempt = retries.attempt,
                onError = retries::onError,
                height = pictureHeight + Dimens.statusBarInsets,
                phone = !expanded,
                onFits = { pictureFits = it },
                scrolledPx = scrolledPx,
            )
        }
        // The art spans the whole width; the cover and text line up with the page column below.
        Column(modifier = Modifier.pageColumn(scale.pad).fillMaxWidth()) {
            SpacerTopBarWithStatusBarInsets()
            if (expanded) {
                val lift =
                    if (hasPicture) {
                        pictureHeight - scale.over - Dimens.backTopBarHeight
                    } else {
                        LiftWithoutPictureExpanded
                    }
                Spacer(Modifier.height(lift.coerceAtLeast(Dimens.space3)))
                ExpandedLead(details, hasPicture, relation, info, loadingRelease)
                Spacer(Modifier.height(Dimens.space10))
            } else {
                val lift =
                    if (hasPicture) {
                        pictureHeight - CoverOverlapCompact - Dimens.backTopBarHeight
                    } else {
                        LiftWithoutPictureCompact
                    }
                Spacer(Modifier.height(lift.coerceAtLeast(Dimens.space3)))
                Row(horizontalArrangement = Arrangement.spacedBy(scale.gap), verticalAlignment = Alignment.Top) {
                    HeroCover(details, scale.coverWidth, loadingRelease)
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .heightIn(min = scale.coverWidth / COVER_ASPECT_RATIO)
                                .padding(top = if (hasPicture) TitleTopCompactOverPicture else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                    ) {
                        GameStatusBadges(statusBadges, placeholder = loadingRelease)
                        HeroTitle(name = details.name, scale = scale, placeholder = loadingRelease)
                        relation?.invoke()
                    }
                }
                Column(
                    modifier = Modifier.padding(top = Dimens.space5),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                ) {
                    info()
                    GameScores(scores, compact = true, placeholder = loadingRelease)
                }
                Spacer(Modifier.height(Dimens.space6 + Dimens.micro * 2))
            }
        }
    }
}

@Composable
private fun windowWidthPx(): Int {
    val window = windowSize()
    // Wide layouts pick by the window's width, which the picture never exceeds.
    return with(LocalDensity.current) { window.width.roundToPx() }
}

/**
 * The wide hero's lead: the cover, with the scores under it from 1280 dp, and the title block over the rest. With a
 * picture, the title block sits on a shade tied to its text: clear the window's [HeroScale.fade] above its first
 * line, 80% Ink at it, and Ink past its last. It is drawn behind the whole row, so the cover stays over it, and spans
 * the window, which clips it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedLead(
    details: GameDetails,
    hasPicture: Boolean,
    relation: (@Composable () -> Unit)?,
    info: @Composable () -> Unit,
    loadingRelease: Boolean,
) {
    val scale = heroScale(windowSize(), compact = false)
    val statusBadges = details.badges.filter { it !is GameBadge.Score }
    val scores = details.badges.filterIsInstance<GameBadge.Score>()
    // The title block's box and its text, measured, so the shade starts above the first line.
    var headHeight by remember { mutableIntStateOf(0) }
    var textHeight by remember { mutableIntStateOf(0) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(scale.gap),
        verticalAlignment = Alignment.Top,
        modifier =
            Modifier.drawBehind {
                if (!hasPicture || headHeight == 0) return@drawBehind
                val top = headHeight - textHeight - scale.fade.toPx()
                val bottom = headHeight + ShadeBelowTitle.toPx()
                val firstLine = scale.fade.toPx() / (bottom - top)
                drawRect(
                    Brush.verticalGradient(
                        0f to hero.copy(alpha = 0f),
                        firstLine to hero.copy(alpha = SHADE_AT_FIRST_LINE),
                        1f to hero,
                        startY = top,
                        endY = bottom,
                    ),
                    topLeft = Offset(-SHADE_REACH, top),
                    size = Size(size.width + 2 * SHADE_REACH, bottom - top),
                )
            },
    ) {
        Column(
            modifier = Modifier.width(scale.coverWidth),
            verticalArrangement = Arrangement.spacedBy(Dimens.space5),
        ) {
            HeroCover(details, scale.coverWidth, loadingRelease)
            if (scale.scoresUnderCover) GameScores(scores, compact = false, placeholder = loadingRelease)
        }
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier =
                    Modifier
                        .heightIn(min = if (hasPicture) scale.over - HeadShorterThanReach else 0.dp)
                        .onSizeChanged { headHeight = it.height },
                contentAlignment = Alignment.BottomStart,
            ) {
                Column(
                    modifier = Modifier.onSizeChanged { textHeight = it.height },
                    verticalArrangement = Arrangement.spacedBy(HeadGapExpanded),
                ) {
                    GameStatusBadges(statusBadges, placeholder = loadingRelease)
                    HeroTitle(name = details.name, scale = scale, placeholder = loadingRelease)
                    relation?.invoke()
                }
            }
            Column(
                modifier = Modifier.padding(top = Dimens.space5).widthIn(max = HeroInfoMaxWidth),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
            ) {
                info()
                if (!scale.scoresUnderCover) GameScores(scores, compact = false, placeholder = loadingRelease)
            }
        }
    }
}

/** What is under the title: the strap line, the editions, your row, and the platforms with the genre tags. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroInfo(
    details: GameDetails,
    versions: (@Composable () -> Unit)?,
    libraryActions: @Composable () -> Unit,
    onGenreClick: ((GenreTag) -> Unit)?,
    loadingRelease: Boolean,
) {
    StrapLine(details.releaseDate, details.developer, placeholder = loadingRelease)
    versions?.invoke()
    libraryActions()
    if (details.platformNames.isNotEmpty() || details.genres.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.placeholder(visible = loadingRelease, shape = CornerShapes.small),
        ) {
            if (details.platformNames.isNotEmpty()) PlatformFact(details.platformNames, resetKey = details.releaseId)
            if (details.genres.isNotEmpty()) {
                GenreTags(details.genres, onGenreClick, placeholder = loadingRelease, onHero = true)
            }
        }
    }
}

/**
 * The cover at the hero's width and the covers' 3:4 ratio. Its size is fixed before the image loads, so nothing
 * moves when it arrives, and the raised neutral shows until then. A game without a cover, or whose cover fails to load
 * after its retries, shows the plate in the same box, so the column beside it does not jump.
 */
@Composable
private fun HeroCover(
    details: GameDetails,
    width: Dp,
    placeholder: Boolean,
) {
    val retries = rememberCoverRetries(details.coverImageUrl)
    val box =
        Modifier
            .width(width)
            .aspectRatio(COVER_ASPECT_RATIO)
            .placeholder(visible = placeholder, shape = CornerShapes.small)
            .clip(CornerShapes.small)
            .background(heroControl)
            .border(Dimens.one, heroText.copy(alpha = COVER_RING_ALPHA), CornerShapes.small)
    val showsFallback = !placeholder && (details.coverImageUrl.isBlank() || retries.failed)
    if (showsFallback) {
        FallbackPlate(
            seed = details.id.toString(),
            contentDescription = details.name.toContentDescription(),
            onInk = true,
            modifier = box,
        )
        return
    }
    AsyncImage(
        // Its own memory key: the hero shows the cover at another size than the cards, which would otherwise swap the
        // decoded size in the memory cache back and forth. The download itself is shared with the card's. Keyed by the
        // image, not the page: a game's versions share the page but each has its own cover.
        model =
            rememberCachedImageRequest(
                data = details.coverImageUrl,
                memoryCacheKey = "gdc-${details.coverImageUrl}",
            ).forAttempt(retries.attempt),
        contentDescription = details.name.toContentDescription(),
        contentScale = ContentScale.Crop,
        onError = { retries.onError() },
        modifier = box,
    )
}

/**
 * The game's name as the screen's heading, three lines at most, and on a phone five for a name over 40 characters,
 * which also steps down one size. The whole name is there for screen readers.
 */
@Composable
private fun HeroTitle(
    name: String,
    scale: HeroScale,
    placeholder: Boolean,
) {
    val long = name.length > LONG_TITLE_LENGTH
    val compact = scale.compact
    // The guide's sizes for the window's class, on the design's line heights for a phone or a wide layout.
    val base = if (compact) productType.gameTitleMobile else productType.displayLg
    val style = base.copy(fontSize = if (long) scale.longTitleSize else scale.titleSize)
    Text(
        text = name,
        style = style,
        color = heroText,
        maxLines = if (compact && long) TITLE_LINES_LONG_COMPACT else TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .trimHeading(bottom = if (compact) TitleTrimCompact else TitleTrimDesktop)
                .semantics { heading() }
                .placeholder(visible = placeholder, shape = CornerShapes.small),
    )
}

private const val COVER_RING_ALPHA = 0.14f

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
            libraryActions = {},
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
            libraryActions = {},
            onGenreClick = null,
        )
    }
}
