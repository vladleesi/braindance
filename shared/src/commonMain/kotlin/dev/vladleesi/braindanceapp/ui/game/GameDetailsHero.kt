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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.system.windowSize
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.FallbackPlate
import dev.vladleesi.braindanceapp.ui.components.SpacerTopBarWithStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.TagSize
import dev.vladleesi.braindanceapp.ui.components.forAttempt
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.rememberCoverRetries
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.canvas
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.placeholderSemantics
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import dev.vladleesi.braindanceapp.utils.toContentDescription
import dev.vladleesi.braindanceapp.utils.trimHeading

// What Compose adds below a game title, measured against the design.
private val TitleTrimDesktop = 8.dp
private val TitleTrimCompact = 5.dp
private val HeroInfoMaxWidth = Dimens.readableTextWidth

// The hero's measures come from the hero scaling guide (see [heroScale]). A phone's cover reaches 80 dp up into the
// picture, and its text starts 8 dp under it.
private val CoverOverlapCompact = 80.dp
private val TitleTopCompactOverPicture = 88.dp
private val LiftWithoutPictureExpanded = Dimens.space8
private val LiftWithoutPictureCompact = Dimens.space3
private val HeadGapExpanded = 10.dp

// A title steps down one size past this many characters.
private const val LONG_TITLE_LENGTH = 40
private const val TITLE_LINES = 3
private const val TITLE_PLACE_FRACTION = 0.7f
private const val STRAP_PLACE_FRACTION = 0.6f
private const val TAGS_PLACE_FRACTION = 0.5f

// Between the platforms and the genre tags when they take two lines.
private val FactsLineGap = Dimens.space3 - Dimens.micro
private const val TITLE_LINES_LONG_COMPACT = 5

/**
 * The top of the game details screen, in the theme's own colors. The picture, the game's key art, sits across the top
 * as a plate, and only the cover reaches up into it. Under it come the status tag, the title, the game this one belongs
 * to ([relation]), the date and developer, the editions ([versions]), your row ([libraryActions]), the platforms and
 * genre tags, and the scores, and a 1 dp line ends it. A game without key art, or whose art cannot be shown, closes up:
 * the cover does not stand in as the picture. [onPictureShown] says which of the two it is, for the bar over it.
 *
 * [expanded] is for tablets and wide windows: a poster-sized cover with the scores under it, and everything else in a
 * column beside the cover. On phones the cover is small, the title beside it, and the rest runs the page's width. The
 * callbacks and slots come from the screen. [scrolledPx] moves the picture with a parallax as the page scrolls (see
 * [GameHeroPicture]). While [loadingRelease], another version's cover, title, and strap line are loading: the current
 * ones keep their place as shimmering placeholders of their exact size, so nothing moves until the new ones arrive. The
 * editions and your row never shimmer.
 *
 * While [waiting], the page is opening and [details] hold only what a card told. The strap line and the platforms keep
 * their places, and so does the picture when one is expected, so the cover and the title stay where they are when the
 * rest arrives. The places shimmer with [shimmer].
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
    waiting: Boolean = false,
    shimmer: Boolean = false,
    scrolledPx: () -> Int = { 0 },
    onPictureShown: (Boolean) -> Unit = {},
) {
    val statusBadges = details.badges.filter { it !is GameBadge.Score }
    val scores = details.badges.filterIsInstance<GameBadge.Score>()
    // A page that opens shows the cover and the title at once, unless no card has told them.
    val coverAndTitleShimmer = loadingRelease || (shimmer && details.name.isEmpty())
    val info: @Composable () -> Unit = {
        if (waiting) {
            HeroInfoPlaces(libraryActions, compact = !expanded, shimmer)
        } else {
            HeroInfo(details, versions, libraryActions, onGenreClick, loadingRelease)
        }
    }
    val window = windowSize()
    val scale = heroScale(window, compact = !expanded)
    val pictureHeight = scale.band + Dimens.statusBarInsets
    val pictureWidth = heroPictureWidth(window.width, pictureHeight)
    val pictureUrl = details.backdrop?.urlFor(with(LocalDensity.current) { pictureWidth.roundToPx() })
    val retries = rememberCoverRetries(pictureUrl)
    // Whether the loaded picture fits the band by the guide's rule. Until it has loaded, the hero keeps its place.
    var pictureFits by remember(pictureUrl) { mutableStateOf(true) }
    val hasPicture = pictureUrl != null && !retries.failed && pictureFits
    val roomForPicture = hasPicture || details.expectsBackdrop
    val reportPicture by rememberUpdatedState(onPictureShown)
    LaunchedEffect(hasPicture) { reportPicture(hasPicture) }
    Box(modifier = modifier.fillMaxWidth().bottomLine(line)) {
        if (pictureUrl != null && !retries.failed) {
            GameHeroPicture(
                imageUrl = pictureUrl,
                attempt = retries.attempt,
                onError = retries::onError,
                height = pictureHeight,
                phone = !expanded,
                onFits = { pictureFits = it },
                scrolledPx = scrolledPx,
            )
        }
        // The art spans the whole width; the cover and text line up with the page column below.
        Column(modifier = Modifier.pageColumn(pageGutter()).fillMaxWidth()) {
            SpacerTopBarWithStatusBarInsets()
            if (expanded) {
                val lift =
                    if (roomForPicture) {
                        scale.band - scale.over - Dimens.backTopBarHeight
                    } else {
                        LiftWithoutPictureExpanded
                    }
                Spacer(Modifier.height(lift.coerceAtLeast(Dimens.space3)))
                ExpandedLead(details, roomForPicture, relation, info, coverAndTitleShimmer)
                Spacer(Modifier.height(Dimens.space10))
            } else {
                val lift =
                    if (roomForPicture) {
                        scale.band - CoverOverlapCompact - Dimens.backTopBarHeight
                    } else {
                        LiftWithoutPictureCompact
                    }
                Spacer(Modifier.height(lift.coerceAtLeast(Dimens.space3)))
                Row(horizontalArrangement = Arrangement.spacedBy(scale.gap), verticalAlignment = Alignment.Top) {
                    HeroCover(details, scale.coverWidth, roomForPicture, coverAndTitleShimmer)
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .heightIn(min = scale.coverWidth / COVER_ASPECT_RATIO)
                                .padding(top = if (roomForPicture) TitleTopCompactOverPicture else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                    ) {
                        GameStatusBadges(statusBadges, placeholder = loadingRelease)
                        HeroTitle(name = details.name, scale = scale, placeholder = coverAndTitleShimmer)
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

/**
 * The wide hero's lead: the cover, with the scores under it from 1280 dp, and the title and everything after it in the
 * column beside. With a picture the cover reaches up into it, and the text starts under it, on the page's color.
 */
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
    Row(horizontalArrangement = Arrangement.spacedBy(scale.gap), verticalAlignment = Alignment.Top) {
        Column(
            modifier = Modifier.width(scale.coverWidth),
            verticalArrangement = Arrangement.spacedBy(Dimens.space5),
        ) {
            HeroCover(details, scale.coverWidth, hasPicture, loadingRelease)
            if (scale.scoresUnderCover) GameScores(scores, compact = false, placeholder = loadingRelease)
        }
        Column(
            modifier = Modifier.weight(1f).padding(top = if (hasPicture) scale.over + scale.textUnder else 0.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.space5),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(HeadGapExpanded)) {
                GameStatusBadges(statusBadges, placeholder = loadingRelease)
                HeroTitle(name = details.name, scale = scale, placeholder = loadingRelease)
                relation?.invoke()
            }
            Column(
                modifier = Modifier.widthIn(max = HeroInfoMaxWidth),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
            ) {
                info()
                if (!scale.scoresUnderCover) GameScores(scores, compact = false, placeholder = loadingRelease)
            }
        }
    }
}

/**
 * What is under the title while the details load: your row, between the places of the strap line and the platforms. On
 * a [compact] page the genre tags seldom fit beside the platforms, so they have a line of their own.
 */
@Composable
private fun HeroInfoPlaces(
    libraryActions: @Composable () -> Unit,
    compact: Boolean,
    shimmer: Boolean,
) {
    LinePlace(productType.strap, STRAP_PLACE_FRACTION, shimmer)
    libraryActions()
    Column(verticalArrangement = Arrangement.spacedBy(FactsLineGap)) {
        LinePlace(platformStyle(), 1f, shimmer)
        if (compact) {
            LinePlace(
                productType.caption,
                TAGS_PLACE_FRACTION,
                shimmer,
                Modifier.heightIn(min = TagSize.Regular.height),
            )
        }
    }
}

/** Room for one line of text in [style], which shimmers while [visible] and says nothing to a screen reader. */
@Composable
internal fun LinePlace(
    style: TextStyle,
    widthFraction: Float,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        // An empty text is measured without the style's font, up to 1 dp lower than the line it stands for.
        text = "\u00A0",
        style = style,
        modifier =
            modifier
                .fillMaxWidth(widthFraction)
                .placeholderSemantics()
                .placeholder(visible = visible, shape = CornerShapes.small),
    )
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
            verticalArrangement = Arrangement.spacedBy(FactsLineGap),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.placeholder(visible = loadingRelease, shape = CornerShapes.small),
        ) {
            if (details.platformNames.isNotEmpty()) PlatformFact(details.platformNames, resetKey = details.releaseId)
            if (details.genres.isNotEmpty()) {
                GenreTags(details.genres, onGenreClick, placeholder = loadingRelease)
            }
        }
    }
}

/**
 * The cover at the hero's width and the covers' 3:4 ratio. Its size is fixed before the image loads, so nothing
 * moves when it arrives, and the raised neutral shows until then. A game without a cover, or whose cover fails to load
 * after its retries, shows the plate in the same box, so the column beside it does not jump. [onPicture] gives it an
 * edge in the page's color, which cuts it out of the picture it reaches into.
 */
@Composable
private fun HeroCover(
    details: GameDetails,
    width: Dp,
    onPicture: Boolean,
    placeholder: Boolean,
) {
    val unnamed = details.name.isEmpty()
    val retries = rememberCoverRetries(details.coverImageUrl)
    val box =
        Modifier
            .width(width)
            .aspectRatio(COVER_ASPECT_RATIO)
            .then(if (onPicture) Modifier.pageEdge(canvas) else Modifier)
            .placeholder(visible = placeholder, shape = CornerShapes.small)
            .clip(CornerShapes.small)
            .background(control)
            .border(Dimens.one, line, CornerShapes.small)
    if (unnamed) {
        Box(box)
        return
    }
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
 * which also steps down one size. The whole name is there for screen readers. A name that is not known yet leaves the
 * place of one line.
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
    val size = if (long) scale.longTitleSize else scale.titleSize
    if (name.isEmpty()) {
        val bottom = if (compact) TitleTrimCompact else TitleTrimDesktop
        LinePlace(base.copy(fontSize = size), TITLE_PLACE_FRACTION, placeholder, Modifier.trimHeading(bottom = bottom))
        return
    }
    // Lines of like length, as the web balances them.
    val style = base.copy(fontSize = size, lineBreak = LineBreak.Heading)
    Text(
        text = name,
        style = style,
        color = foreground,
        maxLines = if (compact && long) TITLE_LINES_LONG_COMPACT else TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .trimHeading(bottom = if (compact) TitleTrimCompact else TitleTrimDesktop)
                .semantics { heading() }
                .placeholder(visible = placeholder, shape = CornerShapes.small),
    )
}

private val CoverEdge = 4.dp

/** A frame of [color] around an element with the cover's corners, drawn outside its box. */
private fun Modifier.pageEdge(color: Color): Modifier =
    drawBehind {
        val edge = CoverEdge.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(-edge, -edge),
            size = Size(size.width + 2 * edge, size.height + 2 * edge),
            cornerRadius = CornerRadius(Dimens.space2.toPx() + edge),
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
