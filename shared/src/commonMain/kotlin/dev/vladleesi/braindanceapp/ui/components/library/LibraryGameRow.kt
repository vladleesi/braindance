// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_added_on
import dev.vladleesi.braindanceapp.resources.library_card_adult
import dev.vladleesi.braindanceapp.resources.library_card_change
import dev.vladleesi.braindanceapp.resources.library_card_remove_unavailable
import dev.vladleesi.braindanceapp.resources.library_card_unavailable
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.FallbackPlate
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.utils.placeholderSemantics
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

private val RowCoverWidth = 48.dp
private val RowCoverHeight = 64.dp
private val RowMetaIconSize = 14.dp
private val RowTextGap = 3.dp
private val SkeletonBarGap = 9.dp
private val SkeletonTitleHeight = 15.dp
private val SkeletonMetaHeight = 12.dp
private const val SKELETON_TITLE_FRACTION = 0.72f
private const val SKELETON_META_FRACTION = 0.4f

/** What tests find the hairlines between rows, and the placeholder rows, by. */
internal const val ROW_RULE_TAG = "library-row-rule"
internal const val ROW_SKELETON_TAG = "library-row-skeleton"

/** A hairline across the page, in the color the design gives the rules between rows. */
@Composable
internal fun LibraryRowRule(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(Dimens.one)
            .background(line)
            .testTag(ROW_RULE_TAG),
    )
}

/**
 * A game on a Library page as a row: a small cover, the title on one line, and under it where the game stands and when
 * it was added ([lead] and [item]'s date). The row is one button named "{title}, Adult, {where it stands}, Added
 * Dec 14". A tap opens the game, a long press opens the picker, and a screen reader's action menu offers the picker
 * too. A game IGDB no longer lists opens the picker on a tap, where it can be removed. A hairline above separates it
 * from the row before. Large text makes the row taller, and the second line breaks only between its two parts.
 */
@Composable
internal fun LibraryGameRow(
    item: LibraryItem,
    lead: LibraryRowLead,
    onOpen: (gameId: Long) -> Unit,
    onQuickAction: () -> Unit,
    modifier: Modifier = Modifier,
    quickActionFocus: FocusRequester = remember { FocusRequester() },
) {
    val facts = item.facts
    val title = facts?.name ?: stringResource(Res.string.library_card_unavailable)
    val added = item.addedText()
    val opens = facts != null && item.gameId.isOpenableGameId()
    val interactionSource = remember { MutableInteractionSource() }
    val actionLabel =
        if (facts == null) {
            stringResource(Res.string.library_card_remove_unavailable)
        } else {
            stringResource(Res.string.library_card_change, title)
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .libraryGameButton(
                    name = libraryGameName(title, adult = facts?.adult == true, label = lead.text, added = added),
                    actionLabel = actionLabel,
                    interactionSource = interactionSource,
                    quickActionFocus = quickActionFocus,
                    onQuickAction = onQuickAction,
                    onTap = { if (opens) onOpen(item.gameId) else onQuickAction() },
                ),
    ) {
        LibraryRowRule()
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.space2),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowCover(facts = facts, id = item.gameId, title = title, interactionSource = interactionSource)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RowTextGap)) {
                Text(
                    text = title,
                    style = productType.bodyMobile.copy(fontWeight = FontWeight.SemiBold),
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                RowMeta(lead = lead, added = added)
            }
        }
    }
}

@Composable
private fun RowCover(
    facts: LibraryGameFacts?,
    id: Long,
    title: String,
    interactionSource: MutableInteractionSource,
) {
    val coverUrl = facts?.coverUrl
    val isAdult = facts?.adult == true
    val hidesArt = facts == null || facts.adult
    Box(Modifier.size(width = RowCoverWidth, height = RowCoverHeight)) {
        if (hidesArt) {
            // An adult game never shows art, and a game IGDB dropped has none: the plate, as a failed cover shows.
            Box(Modifier.fillMaxSize().clip(CornerShapes.thumbnail)) {
                FallbackPlate(seed = "lib-$id", contentDescription = null, modifier = Modifier.fillMaxSize())
                if (isAdult) {
                    Text(
                        text = stringResource(Res.string.library_card_adult),
                        style = productType.caption,
                        color = foreground,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Dimens.space1),
                    )
                }
            }
        } else {
            CardCover(
                imageUrl = coverUrl.orEmpty(),
                memoryCacheKey = "lib-$id",
                contentDescription = title,
                aspectRatio = COVER_ASPECT_RATIO,
                interactionSource = interactionSource,
                shape = CornerShapes.thumbnail,
                withEcho = true,
            )
        }
    }
}

/**
 * The line under a row's title. Each part is whole: a long status wraps inside itself, and the date, which is "Added
 * Dec 14", never splits, so a narrow line or large text moves the date under the status and does not cut it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowMeta(
    lead: LibraryRowLead,
    added: String?,
) {
    val style = productType.meta.copy(fontWeight = FontWeight.Normal)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space1),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead.text != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                lead.icon?.let { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = textMuted,
                        modifier = Modifier.padding(end = Dimens.space1 + Dimens.micro).size(RowMetaIconSize),
                    )
                }
                Text(text = if (added != null) "${lead.text} ·" else lead.text, style = style, color = textMuted)
            }
        }
        if (added != null) {
            Text(
                text = stringResource(Res.string.library_added_on, added),
                style = style,
                color = textMuted,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * The placeholder for a [LibraryGameRow] while the first page loads or the next one is read: the same hairline, cover
 * block and two bars, in the row's own height, so the rows that replace it land where it was.
 */
@Composable
internal fun LibraryRowSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().testTag(ROW_SKELETON_TAG).placeholderSemantics()) {
        LibraryRowRule()
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.space2),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = RowCoverWidth, height = RowCoverHeight)
                    .clip(CornerShapes.thumbnail)
                    .shimmerEffect(),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SkeletonBarGap)) {
                SkeletonBar(height = SkeletonTitleHeight, widthFraction = SKELETON_TITLE_FRACTION)
                SkeletonBar(height = SkeletonMetaHeight, widthFraction = SKELETON_META_FRACTION)
            }
        }
    }
}

@Composable
private fun SkeletonBar(
    height: Dp,
    widthFraction: Float,
) {
    Box(
        Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(CornerShapes.thumbnail)
            .shimmerEffect(),
    )
}

private val PreviewLead = LibraryRowLead("Playing", icon = null)

@Preview
@Composable
internal fun LibraryGameRowDarkPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4)) {
            LibraryGameRow(
                item =
                    LibraryItem(
                        1,
                        GameStanding.InCollection(LibraryStatus.Playing),
                        LibraryGameFacts("Hollow Knight: Silksong", null, null, adult = false),
                        addedOn = LocalDate.parse("2026-12-14"),
                    ),
                lead = PreviewLead,
                onOpen = {},
                onQuickAction = {},
            )
            LibraryRowSkeleton()
            LibraryRowRule()
        }
    }
}

@Preview
@Composable
internal fun LibraryGameRowLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.padding(Dimens.space4)) {
            LibraryGameRow(
                item = LibraryItem(2, GameStanding.NotInLibrary, null, addedOn = null),
                lead = LibraryRowLead("IGDB no longer lists this game.", icon = null),
                onOpen = {},
                onQuickAction = {},
            )
            LibraryRowRule()
        }
    }
}
