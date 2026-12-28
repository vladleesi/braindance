// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.desktop_hero_action
import dev.vladleesi.braindanceapp.resources.desktop_hero_description
import dev.vladleesi.braindanceapp.resources.home_cover_description
import dev.vladleesi.braindanceapp.resources.home_free_giveaways
import dev.vladleesi.braindanceapp.resources.home_headline_lines
import dev.vladleesi.braindanceapp.resources.home_hero_eyebrow
import dev.vladleesi.braindanceapp.resources.home_live_events
import dev.vladleesi.braindanceapp.resources.home_out_this_week
import dev.vladleesi.braindanceapp.resources.home_screen_popular_most_anticipated
import dev.vladleesi.braindanceapp.resources.home_screen_popular_right_now
import dev.vladleesi.braindanceapp.resources.home_see_giveaways
import dev.vladleesi.braindanceapp.resources.home_today
import dev.vladleesi.braindanceapp.resources.home_what_is_braindance
import dev.vladleesi.braindanceapp.resources.rank_number
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.components.ButtonPalette
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.InlineAction
import dev.vladleesi.braindanceapp.ui.components.PosterHeading
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.RankTag
import dev.vladleesi.braindanceapp.ui.components.RunningHead
import dev.vladleesi.braindanceapp.ui.components.TagSize
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.buttonTextStyle
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroDivider
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.plateTonesDark
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.utils.designLineHeight
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.twoDigits
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

private const val LEAD_LINE_HEIGHT = 1.6f
private const val COVER_COUNT = 3
private const val COVER_ASPECT_RATIO = 3f / 4f

// The banner's own width decides its layout. It is 32 dp narrower than the window, so the widths are the web's less 32.
private val StackedMaxWidth = 728.dp
private val PhoneMaxWidth = 568.dp
private val WideMinWidth = 1068.dp
private val CountBesideMinWidth = 328.dp
private val WideCountBesideMinWidth = 900.dp
private val SmallPhoneMaxWidth = 328.dp
private val LeadMaxWidth = 460.dp

private val PhoneCoversHeight = 190.dp
private val PhoneCoverMaxWidth = 108.dp
private val PhoneCoverStep = 12.dp
private val CoverStep = 36.dp
private val CoverRankTop = 8.dp
private val CoverRankHang = 5.dp
private val PhoneButtonPadding = PaddingValues(horizontal = 10.dp, vertical = Dimens.space3)
private val PhonePosterSize = 44.sp
private val SmallPhonePosterSize = 38.sp
private val PosterSize = 48.sp

/** The banner's three layouts: a phone's, a stack with larger covers, and the text beside the covers. */
private enum class HeroLayout { Phone, Stacked, SideBySide }

/**
 * Home's welcome banner: what Braindance is for, the ways in, what is on it today, and up to three covers from Popular
 * and Most anticipated, each opening its game and numbered with its place in its list. It is Ink in both themes. The
 * words and the buttons need no data, so they show at once. While [banner] is null the covers and the counts are
 * placeholders in the room they will take. With no cover to show, their block is left out.
 */
@Composable
internal fun HomeHero(
    banner: HomeBanner?,
    actions: HomeHeroActions,
    modifier: Modifier = Modifier,
) {
    // Ink on the canvas has no edge in the dark theme, so the card gets a hairline of the surface color there.
    val edge = if (LocalAppColors.current.isLight) hero else surface
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(CornerShapes.large)
            .background(hero)
            .border(Dimens.one, edge, CornerShapes.large),
    ) {
        val width = maxWidth
        val layout =
            when {
                width < PhoneMaxWidth -> HeroLayout.Phone
                width < StackedMaxWidth -> HeroLayout.Stacked
                else -> HeroLayout.SideBySide
            }
        val hasCovers = banner == null || banner.covers.isNotEmpty()
        if (layout == HeroLayout.SideBySide) {
            Row {
                HeroText(
                    banner = banner,
                    actions = actions,
                    layout = layout,
                    width = width,
                    modifier = Modifier.weight(1f).padding(start = 32.dp, top = 32.dp, end = 20.dp, bottom = 28.dp),
                )
                if (hasCovers) {
                    HeroCovers(
                        banner = banner,
                        layout = layout,
                        coverWidth = if (width >= WideMinWidth) 140.dp else 116.dp,
                        onGameClick = actions.openGame,
                        modifier = Modifier.padding(top = 40.dp, end = 24.dp, bottom = 28.dp),
                    )
                }
            }
        } else {
            val phone = layout == HeroLayout.Phone
            Column {
                if (hasCovers) {
                    HeroCovers(
                        banner = banner,
                        layout = layout,
                        coverWidth = if (phone) PhoneCoverMaxWidth else 116.dp,
                        onGameClick = actions.openGame,
                        modifier =
                            if (phone) {
                                Modifier
                                    .height(PhoneCoversHeight)
                                    .padding(start = Dimens.space5, top = Dimens.space5, end = Dimens.space5)
                            } else {
                                Modifier.padding(start = 32.dp, top = 28.dp, end = 32.dp)
                            },
                    )
                }
                HeroText(
                    banner = banner,
                    actions = actions,
                    layout = layout,
                    width = width,
                    modifier = Modifier.padding(if (phone) Dimens.space5 else 32.dp),
                )
            }
        }
    }
}

@Composable
private fun HeroText(
    banner: HomeBanner?,
    actions: HomeHeroActions,
    layout: HeroLayout,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val phone = layout == HeroLayout.Phone
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space6)) {
        RunningHead(text = stringResource(Res.string.home_hero_eyebrow), onHero = true)
        Column(verticalArrangement = Arrangement.spacedBy(if (phone) Dimens.space3 else Dimens.space4)) {
            PosterHeading(
                lines = stringArrayResource(Res.array.home_headline_lines),
                size =
                    when {
                        !phone -> PosterSize
                        width < SmallPhoneMaxWidth -> SmallPhonePosterSize
                        else -> PhonePosterSize
                    },
            )
            Text(
                text = stringResource(Res.string.desktop_hero_description),
                style = productType.bodyMobile.copy(lineHeight = designLineHeight(LEAD_LINE_HEIGHT)),
                color = heroTextMuted,
                modifier = Modifier.widthIn(max = LeadMaxWidth),
            )
            HeroActions(actions = actions, phone = phone, modifier = Modifier.padding(top = Dimens.space2))
        }
        val besideNumber = if (phone) width >= CountBesideMinWidth else width >= WideCountBesideMinWidth
        HeroToday(banner = banner, actions = actions, phone = phone, besideNumber = besideNumber)
    }
}

/** The two ways in and the quiet link to the page about Braindance. */
@Composable
private fun HeroActions(
    actions: HomeHeroActions,
    phone: Boolean,
    modifier: Modifier = Modifier,
) {
    val explore = @Composable { buttonModifier: Modifier, padding: PaddingValues ->
        PrimaryButton(
            text = stringResource(Res.string.desktop_hero_action),
            onClick = actions.openDiscover,
            palette = ButtonPalette.OnDarkBackground,
            contentPadding = padding,
            modifier = buttonModifier,
        )
    }
    val giveaways = @Composable { buttonModifier: Modifier, padding: PaddingValues ->
        TonalButton(
            onClick = actions.openGiveaways,
            palette = ButtonPalette.OnDarkBackground,
            contentPadding = padding,
            modifier = buttonModifier.heightIn(min = Dimens.controlXl),
        ) {
            Text(
                stringResource(Res.string.home_see_giveaways),
                style = buttonTextStyle(FontWeight.Medium),
                maxLines = 1,
            )
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space1)) {
        if (phone) {
            // The primary button's trail reaches 6 dp past it, so the buttons leave room for it.
            EqualOrStacked(gap = Dimens.buttonGap, modifier = Modifier.fillMaxWidth().padding(end = 6.dp)) {
                explore(Modifier, PhoneButtonPadding)
                giveaways(Modifier, PhoneButtonPadding)
            }
        } else {
            val padding = PaddingValues(horizontal = Dimens.space6, vertical = Dimens.space3)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.buttonGap),
                verticalArrangement = Arrangement.spacedBy(Dimens.buttonGap),
            ) {
                explore(Modifier, padding)
                giveaways(Modifier, padding)
            }
        }
        InlineAction(
            label = AnnotatedString(stringResource(Res.string.home_what_is_braindance)),
            onClick = actions.openAbout,
            style = productType.label.copy(textDecoration = TextDecoration.Underline),
            color = heroTextMuted,
        )
    }
}

/** Lays its children side by side at one width when every one fits in its share, and one under another when not. */
@Composable
private fun EqualOrStacked(
    gap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val share = (constraints.maxWidth - gapPx * (measurables.size - 1)) / measurables.size
        val sideBySide = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= share }
        val childWidth = if (sideBySide) share else constraints.maxWidth
        val measuredChildren = measurables.map { it.measure(Constraints(minWidth = childWidth, maxWidth = childWidth)) }
        val height =
            if (sideBySide) {
                measuredChildren.maxOf { it.height }
            } else {
                measuredChildren.sumOf { it.height } + gapPx * (measuredChildren.size - 1)
            }
        layout(constraints.maxWidth, height) {
            var offset = 0
            measuredChildren.forEach { placeable ->
                if (sideBySide) {
                    placeable.placeRelative(offset, 0)
                    offset += childWidth + gapPx
                } else {
                    placeable.placeRelative(0, offset)
                    offset += placeable.height + gapPx
                }
            }
        }
    }
}

/** One of the counts under "On Braindance today". */
private class HeroCount(
    val number: Int,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * "On Braindance today": the week's releases, the free giveaways and the live events, each opening its page. A count
 * that is unknown or zero is left out, and the row with it when none is left.
 */
@Composable
private fun HeroToday(
    banner: HomeBanner?,
    actions: HomeHeroActions,
    phone: Boolean,
    besideNumber: Boolean,
) {
    val week = banner?.outThisWeek ?: 0
    val free = banner?.freeGiveaways ?: 0
    val live = banner?.liveEvents ?: 0
    val counts =
        listOf(
            HeroCount(week, stringResource(Res.string.home_out_this_week), actions.openReleases),
            HeroCount(free, pluralStringResource(Res.plurals.home_free_giveaways, free), actions.openGiveaways),
            HeroCount(live, pluralStringResource(Res.plurals.home_live_events, live), actions.openEvents),
        ).filter { banner == null || it.number > 0 }
    if (counts.isEmpty()) return
    val title = stringResource(Res.string.home_today)
    Column(
        modifier = if (banner == null) Modifier.clearAndSetSemantics {} else Modifier,
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        Text(
            text = title.uppercase(),
            style = productType.strap,
            color = heroTextMuted,
            modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(title) },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = SharedRoom,
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            counts.forEachIndexed { index, count ->
                HeroCountLink(
                    count = count,
                    loading = banner == null,
                    first = index == 0,
                    phone = phone,
                    besideNumber = besideNumber,
                )
            }
        }
    }
}

/** Gives each item of a row its own width and an equal share of what is left, as CSS `flex: 1 1 auto` does. */
private object SharedRoom : Arrangement.Horizontal {
    override fun Density.arrange(
        totalSize: Int,
        sizes: IntArray,
        layoutDirection: LayoutDirection,
        outPositions: IntArray,
    ) {
        val share = (totalSize - sizes.sum()).coerceAtLeast(0) / sizes.size.coerceAtLeast(1)
        var start = 0
        sizes.forEachIndexed { index, size ->
            outPositions[index] = if (layoutDirection == LayoutDirection.Ltr) start else totalSize - start - size
            start += size + share
        }
    }
}

@Composable
private fun HeroCountLink(
    count: HeroCount,
    loading: Boolean,
    first: Boolean,
    phone: Boolean,
    besideNumber: Boolean,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val divider = heroDivider
    val description = "${count.number} ${count.label}"
    // On phones a label breaks after its first word: "out / this week".
    val label = if (phone) count.label.replaceFirst(' ', '\n') else count.label
    val parts = @Composable {
        CountPlate(loading) {
            Text(
                text = twoDigits(count.number),
                style = productType.numeral(if (phone) 22.sp else 32.sp),
                color = heroText,
                maxLines = 1,
            )
        }
        CountPlate(loading) {
            Text(
                text = label,
                style = productType.caption.copy(fontSize = if (phone) 11.sp else 13.sp, lineHeight = 1.3.em),
                color = heroTextMuted,
            )
        }
    }
    val link =
        if (loading) {
            Modifier
        } else {
            Modifier
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.small)
                .cardClickable(interactionSource, count.onClick)
                .semantics(mergeDescendants = true) { contentDescription = description }
        }
    Box(
        modifier =
            Modifier
                .drawBehind {
                    if (!first) drawRect(divider, size = Size(Dimens.one.toPx(), size.height))
                }.padding(start = if (first) 0.dp else Dimens.one + if (phone) 10.dp else Dimens.space4)
                .then(link)
                .padding(vertical = Dimens.space1),
    ) {
        if (besideNumber) {
            Row(
                modifier = Modifier.clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(if (phone) 6.dp else Dimens.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) { parts() }
        } else {
            Column(
                modifier = Modifier.clearAndSetSemantics {},
                verticalArrangement = Arrangement.spacedBy(if (phone) Dimens.space1 else 6.dp),
            ) { parts() }
        }
    }
}

/** [content], or while [loading] a plate in its size, so nothing moves when the numbers arrive. */
@Composable
private fun CountPlate(
    loading: Boolean,
    content: @Composable () -> Unit,
) {
    if (!loading) return content()
    Box(Modifier.clip(RoundedCornerShape(Dimens.space1)).background(heroControl)) {
        Box(Modifier.alpha(0f)) { content() }
    }
}

/** The covers in a row, each lower than the one before. From 600 dp each has its title and its list under it. */
@Composable
private fun HeroCovers(
    banner: HomeBanner?,
    layout: HeroLayout,
    coverWidth: Dp,
    onGameClick: (id: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val phone = layout == HeroLayout.Phone
    val step = if (phone) PhoneCoverStep else CoverStep
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        repeat(COVER_COUNT) { index ->
            val cover = banner?.covers?.getOrNull(index)
            val place =
                Modifier
                    .then(if (phone) Modifier.weight(1f, fill = false) else Modifier)
                    .padding(top = step * index)
                    .widthIn(max = coverWidth)
                    .fillMaxWidth()
            when {
                cover != null -> HeroCoverCard(cover, withText = !phone, onGameClick = onGameClick, modifier = place)
                banner == null -> HeroCoverPlaceholder(withText = !phone, modifier = place)
                phone -> Spacer(place)
            }
        }
    }
}

@Composable
private fun HeroCoverCard(
    cover: HomeBannerCover,
    withText: Boolean,
    onGameClick: (id: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shelf =
        stringResource(
            if (cover.isAnticipated) {
                Res.string.home_screen_popular_most_anticipated
            } else {
                Res.string.home_screen_popular_right_now
            },
        )
    val description =
        stringResource(
            Res.string.home_cover_description,
            cover.game.title,
            shelf,
            stringResource(Res.string.rank_number, cover.rank),
        )
    Column(
        modifier =
            modifier
                .cardClickable(interactionSource) { onGameClick(cover.game.id) }
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick {
                        onGameClick(cover.game.id)
                        true
                    }
                },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CardCover(
            imageUrl = cover.game.backgroundImageUrl,
            memoryCacheKey = "hh-${cover.game.id}",
            contentDescription = cover.game.title,
            aspectRatio = COVER_ASPECT_RATIO,
            interactionSource = interactionSource,
            withEcho = true,
        ) {
            Box(Modifier.matchParentSize().border(Dimens.one, plateTonesDark.mark, CornerShapes.small))
            RankTag(cover.rank, Modifier.offset(x = -CoverRankHang, y = CoverRankTop), size = TagSize.Small)
        }
        if (withText) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Text(
                    text = cover.game.title,
                    style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                    color = heroText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(shelf, style = productType.caption, color = heroTextMuted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun HeroCoverPlaceholder(
    withText: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(COVER_ASPECT_RATIO)
                .clip(CornerShapes.small)
                .background(heroControl)
                .border(Dimens.one, plateTonesDark.mark, CornerShapes.small),
        )
        if (withText) {
            // The room of the title and the list, which arrive with the cover.
            Column(Modifier.alpha(0f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Text(" ", style = productType.label)
                Text(" ", style = productType.caption)
            }
        }
    }
}

private val PreviewBanner =
    HomeBanner(
        covers =
            List(COVER_COUNT) { index ->
                HomeBannerCover(
                    game = GameCardModel(id = index, title = "Sample game", backgroundImageUrl = ""),
                    isAnticipated = index == COVER_COUNT - 1,
                    rank = index + 1,
                )
            },
        outThisWeek = 12,
        freeGiveaways = 46,
        liveEvents = 2,
    )

@Preview(widthDp = 390)
@Composable
internal fun HomeHeroPreview() {
    BraindanceTheme {
        HomeHero(banner = PreviewBanner, actions = PreviewHeroActions, modifier = Modifier.padding(Dimens.space4))
    }
}

@Preview(widthDp = 390)
@Composable
internal fun HomeHeroLoadingPreview() {
    BraindanceTheme {
        HomeHero(banner = null, actions = PreviewHeroActions, modifier = Modifier.padding(Dimens.space4))
    }
}
