// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_on_lists
import dev.vladleesi.braindanceapp.resources.hero_less
import dev.vladleesi.braindanceapp.resources.hero_lists_more_description
import dev.vladleesi.braindanceapp.resources.hero_more
import dev.vladleesi.braindanceapp.ui.components.MorePill
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.designLineHeight
import org.jetbrains.compose.resources.stringResource

/** How many lists the line names before "+N more". */
private const val NAMED_LISTS = 2
private const val LINE_HEIGHT = 1.85f
private val LineTextSize = 13.sp

/**
 * The player's [lists] a game is on, under the hero's row: "On your lists: Co-op nights, Favorites", each name a link
 * that opens its list. Past the first two a "+N more" pill opens the rest in place, and "Show less" closes them again.
 * It keeps through rotation and starts closed for another edition ([resetKey]). It is for the Ink hero, so it uses its
 * colors in both themes.
 */
@Composable
internal fun OnYourLists(
    lists: List<GameOnList>,
    onOpenList: (String) -> Unit,
    resetKey: Any,
    modifier: Modifier = Modifier,
) {
    val openList by rememberUpdatedState(onOpenList)
    var expanded by rememberSaveable(resetKey) { mutableStateOf(false) }
    val lead = stringResource(Res.string.game_details_on_lists)
    val hidden = lists.size - NAMED_LISTS
    val named = if (expanded || hidden <= 0) lists else lists.take(NAMED_LISTS)
    // The links are underlined text in the hero's text color, never colored, so they read as links on any art.
    val linkStyles =
        remember {
            val link =
                SpanStyle(color = heroText, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
            TextLinkStyles(style = link, hoveredStyle = link, focusedStyle = link)
        }
    val text =
        remember(named, lead) {
            buildAnnotatedString {
                append(lead)
                append(' ')
                named.forEachIndexed { index, list ->
                    withLink(LinkAnnotation.Clickable(tag = list.id, styles = linkStyles) { openList(list.id) }) {
                        append(list.name)
                    }
                    if (index < named.lastIndex) append(", ")
                }
            }
        }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2 - Dimens.micro),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style =
                productType.label.copy(
                    fontSize = LineTextSize,
                    fontWeight = FontWeight.Normal,
                    lineHeight = designLineHeight(LINE_HEIGHT),
                ),
            color = heroTextMuted,
        )
        if (hidden > 0) {
            MorePill(
                text =
                    if (expanded) {
                        stringResource(
                            Res.string.hero_less,
                        )
                    } else {
                        stringResource(Res.string.hero_more, hidden)
                    },
                actionLabel =
                    if (expanded) {
                        stringResource(Res.string.hero_less)
                    } else {
                        stringResource(Res.string.hero_lists_more_description, hidden)
                    },
                expanded = expanded,
                onClick = { expanded = !expanded },
            )
        }
    }
}
