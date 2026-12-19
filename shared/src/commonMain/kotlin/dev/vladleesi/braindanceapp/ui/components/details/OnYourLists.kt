// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_on_lists
import dev.vladleesi.braindanceapp.resources.game_details_on_lists_and
import dev.vladleesi.braindanceapp.resources.game_details_on_lists_more
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.icons.ListLines
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.viewmodels.GameOnList
import dev.vladleesi.braindanceapp.utils.designLineHeight
import org.jetbrains.compose.resources.stringResource

/** How many lists the line names before it counts the rest. */
private const val NAMED_LISTS = 2
private const val LINE_HEIGHT = 1.6f
private val LineTextSize = 13.sp
private val MarkSize = 16.dp

/** The mark sits on the first line of text, which is taller than the mark. */
private val MarkTopOffset = 3.dp

/**
 * The player's [lists] a game is on, under the hero's library buttons: "On your lists: Co-op nights, Favorites and 2
 * more". Each name is a link that opens its list. Past the first two the rest are counted, and the count opens the
 * picker, where every list the game is on is ticked. It is for the Ink hero, so it uses its colors in both themes.
 */
@Composable
internal fun OnYourLists(
    lists: List<GameOnList>,
    onOpenList: (String) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openList by rememberUpdatedState(onOpenList)
    val showAll by rememberUpdatedState(onShowAll)
    val lead = stringResource(Res.string.game_details_on_lists)
    val and = stringResource(Res.string.game_details_on_lists_and)
    val named = lists.take(NAMED_LISTS)
    val rest = lists.size - named.size
    val more = stringResource(Res.string.game_details_on_lists_more, rest)
    // The links are underlined text in the hero's text color, never colored, so they read as links on any art.
    val linkStyles =
        remember {
            val link =
                SpanStyle(color = heroText, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
            TextLinkStyles(style = link, hoveredStyle = link, focusedStyle = link)
        }
    val text =
        remember(lists, lead, and, more) {
            buildAnnotatedString {
                append(lead)
                append(' ')
                named.forEachIndexed { index, list ->
                    withLink(LinkAnnotation.Clickable(tag = list.id, styles = linkStyles) { openList(list.id) }) {
                        append(list.name)
                    }
                    when {
                        index < named.lastIndex -> append(", ")
                        rest > 0 -> append(" $and ")
                    }
                }
                if (rest > 0) {
                    withLink(LinkAnnotation.Clickable(tag = "more", styles = linkStyles) { showAll() }) {
                        append(more)
                    }
                }
            }
        }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = ListLines,
            contentDescription = null,
            tint = heroTextMuted,
            modifier = Modifier.padding(top = MarkTopOffset).size(MarkSize),
        )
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
    }
}
