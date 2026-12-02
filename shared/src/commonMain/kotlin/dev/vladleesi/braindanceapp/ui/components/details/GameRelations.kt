// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import ChevronLeft
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.data.models.games.GameKind
import dev.vladleesi.braindanceapp.navigation.routeLink
import dev.vladleesi.braindanceapp.navigation.routeTextLink
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_related
import dev.vladleesi.braindanceapp.resources.game_details_related_contents
import dev.vladleesi.braindanceapp.resources.game_details_related_extras
import dev.vladleesi.braindanceapp.resources.game_details_related_included_in
import dev.vladleesi.braindanceapp.resources.game_details_related_other_versions
import dev.vladleesi.braindanceapp.resources.game_details_related_tab
import dev.vladleesi.braindanceapp.resources.game_details_show_fewer
import dev.vladleesi.braindanceapp.resources.game_details_show_more_choices
import dev.vladleesi.braindanceapp.resources.game_details_version_base
import dev.vladleesi.braindanceapp.resources.game_details_versions
import dev.vladleesi.braindanceapp.resources.game_relation_for
import dev.vladleesi.braindanceapp.resources.game_relation_of
import dev.vladleesi.braindanceapp.resources.game_relation_part_of
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.components.Chip
import dev.vladleesi.braindanceapp.ui.components.DisclosureButton
import dev.vladleesi.braindanceapp.ui.components.DisclosureLayout
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.components.text
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.GameOrigin
import dev.vladleesi.braindanceapp.ui.viewmodels.OriginRelation
import dev.vladleesi.braindanceapp.ui.viewmodels.RelatedCategory
import dev.vladleesi.braindanceapp.ui.viewmodels.RelatedGame
import dev.vladleesi.braindanceapp.ui.viewmodels.RelatedGroup
import dev.vladleesi.braindanceapp.ui.viewmodels.VersionOption
import dev.vladleesi.braindanceapp.ui.viewmodels.VersionSelector
import dev.vladleesi.braindanceapp.utils.designLineHeight
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import dev.vladleesi.braindanceapp.utils.smoothResize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import dev.vladleesi.braindanceapp.ui.style.divider as dividerColor

private const val ORIGIN_LINE_HEIGHT = 1.5f
private const val ROW_TITLE_LINE_HEIGHT = 1.35f

/** Choices a phone shows before "+N more": the selected one. */
private const val COMPACT_SHOWN_CHOICES = 1

/** Versions a wide layout shows before "+N more"; the selected one is always among them. */
private const val WIDE_SHOWN_CHOICES = 6
private const val COVER_ASPECT_RATIO = 3f / 4f
private val ChevronSize = 18.dp
private val RowCoverWidth = 48.dp
private val RowCoverHeight = 64.dp

/** Turns the left chevron to point into the row it opens. */
private const val CHEVRON_RIGHT_DEGREES = 180f
private const val PREVIEW_YEAR = 2015

/**
 * Says what the entry is and links the game it belongs to, in one sentence under the title: "Expansion for The
 * Witcher 3: Wild Hunt". Only the game's name is the link, so it reads as a sentence and wraps like one.
 */
@Composable
fun OriginLine(
    origin: GameOrigin,
    onOpenGame: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = origin.kind.text()
    val openGame by rememberUpdatedState(onOpenGame)
    val sentence =
        when (origin.relation) {
            OriginRelation.FOR -> stringResource(Res.string.game_relation_for, kind, origin.gameName)
            OriginRelation.OF -> stringResource(Res.string.game_relation_of, kind, origin.gameName)
            OriginRelation.PART_OF -> stringResource(Res.string.game_relation_part_of, origin.gameName)
        }
    // The link is underlined text in the hero's text color, never colored, so it reads as a link on any art.
    val linkStyles =
        remember {
            val link =
                SpanStyle(color = heroText, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
            TextLinkStyles(style = link, hoveredStyle = link, focusedStyle = link)
        }
    // The name is found in the formatted sentence, so translations may place it anywhere.
    val nameStart = sentence.lastIndexOf(origin.gameName)
    val nameRange = if (nameStart < 0) null else nameStart until nameStart + origin.gameName.length
    val text =
        remember(sentence, origin) {
            buildAnnotatedString {
                if (nameRange == null) {
                    append(sentence)
                } else {
                    append(sentence.substring(0, nameRange.first))
                    val link = LinkAnnotation.Clickable(tag = "game", styles = linkStyles) { openGame(origin.gameId) }
                    withLink(link) { append(origin.gameName) }
                    append(sentence.substring(nameRange.last + 1))
                }
            }
        }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val linkModifier =
        nameRange?.let { range ->
            Modifier.routeTextLink(
                GameDetailsRoute(origin.gameId),
            ) { position -> layout?.hits(position, range) == true }
        } ?: Modifier
    Text(
        text = text,
        style =
            productType.label.copy(
                fontWeight = FontWeight.Normal,
                lineHeight = designLineHeight(ORIGIN_LINE_HEIGHT),
            ),
        color = heroTextMuted,
        onTextLayout = { layout = it },
        modifier = modifier.then(linkModifier),
    )
}

/** Whether [position] is over one of the characters in [range]. */
internal fun TextLayoutResult.hits(
    position: Offset,
    range: IntRange,
): Boolean {
    // The offset nearest to the position is a caret position, so the character before it may be the one hit.
    val offset = getOffsetForPosition(position)
    return (offset - 1..offset).any { index -> index in range && getBoundingBox(index).contains(position) }
}

/**
 * The game's versions as one row of chips: the base game and its editions and updates. The selected chip is the
 * version the page shows, marked by a check, an accent outline, and the selected state for screen readers. The chips'
 * names say enough, so no line names the selected version's kind. Every other chip opens its version, which has its
 * own address: [versionRoute] of the version's ID. On the Web, a middle click or Ctrl-click opens that address in a
 * new tab.
 *
 * In a [compact] layout, more than two versions collapse to the selected one and a button that shows the rest, so the
 * row stays one line on a phone; wide layouts show up to [WIDE_SHOWN_CHOICES] before collapsing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameVersionSelector(
    selector: VersionSelector,
    compact: Boolean,
    onSelect: (Int) -> Unit,
    versionRoute: (Int) -> NavKey,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Text(
            text = stringResource(Res.string.game_details_versions),
            style = productType.meta,
            color = textMuted,
        )
        CollapsibleChoices(
            choices = selector.options,
            isSelected = { option -> option.id == selector.selectedId },
            maxShown = if (compact) COMPACT_SHOWN_CHOICES else WIDE_SHOWN_CHOICES,
            key = VersionOption::id,
        ) { option, selected ->
            Chip(
                text = option.text(),
                selected = selected,
                onClick = { if (!selected) onSelect(option.id) },
                modifier = Modifier.routeLink(versionRoute(option.id)),
            )
        }
    }
}

/**
 * [choices] as a wrapping row of chips drawn by [chip], with the selected one always shown. More than one choice
 * beyond [maxShown] collapses the rest behind "Show N more". Only visible choices are composed, and the expanded
 * state survives configuration and selection changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> CollapsibleChoices(
    choices: List<T>,
    isSelected: (T) -> Boolean,
    maxShown: Int,
    key: (T) -> Any,
    chip: @Composable (choice: T, selected: Boolean) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selectedIndex = choices.indexOfFirst(isSelected)
    val collapsed = remember(choices, maxShown, selectedIndex) { collapsedChoices(choices, maxShown, selectedIndex) }
    val shown = if (expanded) choices else collapsed
    FlowRow(
        modifier = Modifier.selectableGroup().smoothResize(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        shown.forEach { choice ->
            key(key(choice)) { chip(choice, isSelected(choice)) }
        }
        if (collapsed.size < choices.size) {
            DisclosureButton(
                label =
                    if (expanded) {
                        stringResource(Res.string.game_details_show_fewer)
                    } else {
                        stringResource(Res.string.game_details_show_more_choices, choices.size - collapsed.size)
                    },
                expanded = expanded,
                onClick = { expanded = !expanded },
                layout = DisclosureLayout.Inline,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

/**
 * The choices a collapsed row shows: all of them when at most one would be hidden, otherwise the first [maxShown] in
 * order, with the one at [selectedIndex] in the last place if it is not among them.
 */
internal fun <T> collapsedChoices(
    choices: List<T>,
    maxShown: Int,
    selectedIndex: Int,
): List<T> {
    if (choices.size <= maxShown + 1) return choices
    val indices = (0 until maxShown).toMutableList()
    if (selectedIndex >= maxShown) indices[indices.lastIndex] = selectedIndex
    return indices.map(choices::get)
}

@Composable
private fun VersionOption.text(): String = label ?: stringResource(Res.string.game_details_version_base)

/**
 * The "Related" heading and, when there are several kinds, tabs that switch between them. Each tab names its kind
 * and how many there are ("DLC and expansions 8"); the selected tab is the filled one with the trail. A phone with more
 * than two tabs shows the selected one and a button that reveals the rest. With one kind there are no tabs: the heading
 * alone says what the rows are.
 */
@Composable
fun RelatedHeader(
    groups: List<RelatedGroup>,
    selected: RelatedCategory,
    compact: Boolean,
    onSelect: (RelatedCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Text(
            text = stringResource(Res.string.game_details_related),
            style = if (compact) productType.h2Mobile else productType.h2,
            modifier = Modifier.semantics { heading() },
        )
        if (groups.size > 1) {
            CollapsibleChoices(
                choices = groups,
                isSelected = { group -> group.category == selected },
                maxShown = if (compact) COMPACT_SHOWN_CHOICES else groups.size,
                key = RelatedGroup::category,
            ) { group, isSelected ->
                val title = stringResource(group.category.title)
                Chip(
                    text = title,
                    count = group.games.size,
                    selected = isSelected,
                    accessibleText = stringResource(Res.string.game_details_related_tab, title, group.games.size),
                    onClick = { onSelect(group.category) },
                )
            }
        }
    }
}

private val RelatedCategory.title: StringResource
    get() =
        when (this) {
            RelatedCategory.EXTRAS -> Res.string.game_details_related_extras
            RelatedCategory.OTHER_VERSIONS -> Res.string.game_details_related_other_versions
            RelatedCategory.INCLUDED_IN -> Res.string.game_details_related_included_in
            RelatedCategory.CONTENTS -> Res.string.game_details_related_contents
        }

/**
 * A related release as a row: a 48×64 thumbnail, its name, what it is with its year ("DLC · 2015"), and a chevron. The
 * whole row opens it. On hover or keyboard focus it takes the control color, and on a phone a [divider] separates it
 * from the row above instead.
 */
@Composable
fun RelatedGameRow(
    game: RelatedGame,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused = interactionSource.isFocusVisible()
    val kind = game.kind.takeIf { it != GameKind.GAME && it != GameKind.OTHER }?.text()
    val meta = listOfNotNull(kind, game.year?.toString()).joinToString(" · ")
    val lineColor = dividerColor
    Row(
        modifier =
            modifier
                .then(
                    if (divider) {
                        Modifier.drawBehind {
                            drawLine(
                                lineColor,
                                Offset.Zero,
                                Offset(size.width, 0f),
                                Dimens.one.toPx(),
                            )
                        }
                    } else {
                        Modifier
                    },
                ).focusRing(focused, CornerShapes.row)
                .clip(CornerShapes.row)
                .background(if (hovered || focused) control else Color.Transparent)
                .indication(interactionSource, LocalIndication.current)
                .cardClickable(interactionSource, GameDetailsRoute(game.id)) { onClick(game.id) }
                .heightIn(min = Dimens.touchMin)
                .padding(Dimens.space2),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3 + Dimens.micro),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowThumbnail(game)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
            Text(
                text = game.title,
                style =
                    productType.label.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = designLineHeight(ROW_TITLE_LINE_HEIGHT),
                    ),
                color = text,
                maxLines = if (desktopLayout() != null) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Text(text = meta, style = productType.caption, color = textMuted, maxLines = 1)
            }
        }
        Icon(
            imageVector = ChevronLeft,
            contentDescription = null,
            tint = textMuted,
            modifier = Modifier.size(ChevronSize).rotate(CHEVRON_RIGHT_DEGREES),
        )
    }
}

@Composable
private fun RowThumbnail(game: RelatedGame) {
    Box(
        modifier =
            Modifier
                .width(RowCoverWidth)
                .height(RowCoverHeight)
                .clip(CornerShapes.thumbnail)
                .background(control),
    ) {
        if (game.coverUrl.isNotBlank()) {
            AsyncImage(
                model = rememberCachedImageRequest(data = game.coverUrl, memoryCacheKey = "rg-${game.coverUrl}"),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private val PreviewSelector =
    VersionSelector(
        options =
            listOf(
                VersionOption(id = 1, label = null, kind = GameKind.GAME),
                VersionOption(id = 2, label = "Game of the Year Edition", kind = GameKind.EDITION),
                VersionOption(id = 3, label = "Complete Edition", kind = GameKind.EDITION),
                VersionOption(id = 4, label = "Free Next-Gen Update", kind = GameKind.UPDATE),
            ),
        selectedId = 4,
    )

private val PreviewRelated =
    listOf(
        RelatedGroup(
            category = RelatedCategory.EXTRAS,
            games =
                listOf("Sample Expansion", "Another Expansion").mapIndexed { index, title ->
                    RelatedGame(id = index, title = title, kind = GameKind.EXPANSION, year = PREVIEW_YEAR + index, "")
                },
        ),
        RelatedGroup(
            category = RelatedCategory.INCLUDED_IN,
            games = listOf(RelatedGame(2, "Sample Game + Another Game", GameKind.BUNDLE, PREVIEW_YEAR + 2, "")),
        ),
    )

@Preview
@Composable
internal fun GameRelationsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            OriginLine(
                origin = GameOrigin(GameKind.EXPANSION, OriginRelation.FOR, gameId = 1, gameName = "Sample Game"),
                onOpenGame = {},
            )
            GameVersionSelector(
                selector = PreviewSelector,
                compact = true,
                onSelect = {},
                versionRoute = ::GameDetailsRoute,
            )
            GameVersionSelector(
                selector = PreviewSelector,
                compact = false,
                onSelect = {},
                versionRoute = ::GameDetailsRoute,
            )
            RelatedHeader(groups = PreviewRelated, selected = RelatedCategory.EXTRAS, compact = true, onSelect = {})
            PreviewRelated.first().games.forEach { game -> RelatedGameRow(game = game, onClick = {}) }
        }
    }
}
