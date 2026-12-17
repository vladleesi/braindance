// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_card_adult
import dev.vladleesi.braindanceapp.resources.library_card_change
import dev.vladleesi.braindanceapp.resources.library_card_remove_unavailable
import dev.vladleesi.braindanceapp.resources.library_card_unavailable
import dev.vladleesi.braindanceapp.resources.library_card_unavailable_body
import dev.vladleesi.braindanceapp.resources.library_card_with_adult
import dev.vladleesi.braindanceapp.resources.library_card_with_label
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondary
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import org.jetbrains.compose.resources.stringResource

/** The most a game id may be for its page to open: the pages take an Int. */
internal fun Long.isOpenableGameId(): Boolean = this in 1..Int.MAX_VALUE

/**
 * A game on a Library page: its cover, a title of two lines (a one-line title keeps the second, so the lines under the
 * cards line up) and one line saying where it stands ([subLabel]). The card is one button named
 * "{title}, Adult, {sub-label}". A tap opens the game, and a long press opens the picker, which a screen reader's
 * action menu offers too, so there is no badge over the cover. A game IGDB no longer lists shows as "Unavailable game":
 * a tap opens the picker too, where it can be removed. [quickActionFocus] lets the picker return focus to the card.
 */
@Composable
internal fun LibraryGameCard(
    item: LibraryItem,
    subLabel: String?,
    onOpen: (gameId: Long) -> Unit,
    onQuickAction: () -> Unit,
    modifier: Modifier = Modifier,
    quickActionFocus: FocusRequester = remember { FocusRequester() },
) {
    val facts = item.facts
    val title = facts?.name ?: stringResource(Res.string.library_card_unavailable)
    val shownLabel = if (facts == null) stringResource(Res.string.library_card_unavailable_body) else subLabel
    val opens = facts != null && item.gameId.isOpenableGameId()
    val adult = facts?.adult == true
    var name = title
    if (adult) name = stringResource(Res.string.library_card_with_adult, name)
    if (shownLabel != null) name = stringResource(Res.string.library_card_with_label, name, shownLabel)
    val interactionSource = remember { MutableInteractionSource() }
    val actionLabel =
        if (facts == null) {
            stringResource(Res.string.library_card_remove_unavailable)
        } else {
            stringResource(Res.string.library_card_change, title)
        }
    val haptics = LocalHapticFeedback.current
    val openPicker = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onQuickAction()
    }
    Column(
        modifier =
            modifier
                .focusRequester(quickActionFocus)
                .pointerHoverIcon(PointerIcon.Hand)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onLongClickLabel = actionLabel,
                    onLongClick = openPicker,
                    onClick = { if (opens) onOpen(item.gameId) else onQuickAction() },
                ).clearAndSetSemantics {
                    contentDescription = name
                    customActions =
                        listOf(
                            CustomAccessibilityAction(actionLabel) {
                                onQuickAction()
                                true
                            },
                        )
                },
    ) {
        CardArt(facts = facts, id = item.gameId, title = title, interactionSource = interactionSource)
        Text(
            text = title,
            style = productType.meta.copy(fontWeight = FontWeight.Bold),
            color = foreground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.space2),
        )
        if (shownLabel != null) {
            Text(
                text = shownLabel,
                style = MaterialTheme.typography.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Dimens.micro),
            )
        }
    }
}

@Composable
private fun CardArt(
    facts: LibraryGameFacts?,
    id: Long,
    title: String,
    interactionSource: MutableInteractionSource,
) {
    val coverUrl = facts?.coverUrl
    if (facts == null || facts.adult || coverUrl.isNullOrBlank()) {
        // No image: a quiet tile. An adult game is tagged and never shows art.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .clip(CornerShapes.small)
                    .background(secondary),
            contentAlignment = Alignment.Center,
        ) {
            if (facts?.adult == true) {
                Tag(text = stringResource(Res.string.library_card_adult))
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.caption,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(Dimens.space2),
                )
            }
        }
    } else {
        CardCover(
            imageUrl = coverUrl,
            memoryCacheKey = "lib-$id",
            contentDescription = title,
            aspectRatio = COVER_ASPECT_RATIO,
            interactionSource = interactionSource,
            withEcho = true,
        )
    }
}

@Preview
@Composable
internal fun LibraryGameCardDarkPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            LibraryGameCard(
                item =
                    LibraryItem(
                        1,
                        GameStanding.InCollection(LibraryStatus.Playing),
                        LibraryGameFacts("Hollow Knight: Silksong", null, null, adult = false),
                    ),
                subLabel = "Playing",
                onOpen = {},
                onQuickAction = {},
                modifier = Modifier.size(width = 120.dp, height = 220.dp),
            )
        }
    }
}

@Preview
@Composable
internal fun LibraryGameCardLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.padding(Dimens.space4)) {
            LibraryGameCard(
                item = LibraryItem(2, GameStanding.NotInLibrary, null),
                subLabel = null,
                onOpen = {},
                onQuickAction = {},
                modifier = Modifier.size(width = 120.dp, height = 220.dp),
            )
        }
    }
}
