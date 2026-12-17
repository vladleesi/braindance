// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import Library
import Plus
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.data.repository.ListSummary
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_games_count
import dev.vladleesi.braindanceapp.resources.library_lists_cap
import dev.vladleesi.braindanceapp.resources.library_lists_caption
import dev.vladleesi.braindanceapp.resources.library_name_with_count
import dev.vladleesi.braindanceapp.resources.library_new_list
import dev.vladleesi.braindanceapp.ui.components.SurfaceCard
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronRight
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.largeCoverUrlAtOrNull
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val CoverWidth = 48.dp
private val CoverHeight = 64.dp
private val CoverStep = 34.dp
private const val MAX_COVERS = 4
private const val PREVIEW_GAMES = 12
private val ChevronSize = 20.dp
private val NewListIconSize = 18.dp

/**
 * A list on the Lists tab: up to four covers stacked in a fan, the name on one line, how many games it holds, and a
 * chevron. The card is one button named "{name}, {n games}"; the covers are decoration.
 */
@Composable
internal fun LibraryListCard(
    list: ListSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val games =
        pluralStringResource(Res.plurals.library_games_count, list.gameCount, list.gameCount.withThousandsSeparators())
    val named = stringResource(Res.string.library_name_with_count, list.name, games)
    val interactionSource = remember { MutableInteractionSource() }
    SurfaceCard(modifier = modifier.widthIn(max = Dimens.readableTextWidth).fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .cardClickable(interactionSource, onClick)
                    .clearAndSetSemantics { contentDescription = named }
                    .padding(Dimens.space3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            CoverStack(list.coverUrls.take(MAX_COVERS))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Text(
                    text = list.name,
                    style = productType.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = games, style = productType.caption, color = textMuted)
            }
            Icon(ChevronRight, contentDescription = null, tint = textMuted, modifier = Modifier.size(ChevronSize))
        }
    }
}

@Composable
private fun CoverStack(covers: List<String>) {
    if (covers.isEmpty()) {
        Box(
            modifier = Modifier.size(CoverWidth, CoverHeight).clip(CornerShapes.small).background(control),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Library, contentDescription = null, tint = textMuted, modifier = Modifier.size(ChevronSize))
        }
        return
    }
    Box(Modifier.size(width = CoverWidth + CoverStep * (covers.size - 1), height = CoverHeight)) {
        covers.forEachIndexed { index, url ->
            AsyncImage(
                model = url.largeCoverUrlAtOrNull(CoverSize.COVER_SMALL_2X) ?: url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .offset(x = CoverStep * index)
                        .size(CoverWidth, CoverHeight)
                        .clip(CornerShapes.thumbnail)
                        .background(control),
            )
        }
    }
}

/** Under the list cards: the way to make another list and what a list is for, or why one cannot be made. */
@Composable
internal fun LibraryListsFooter(
    listCount: Int,
    listCap: Int,
    onNewList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.widthIn(max = Dimens.readableTextWidth).fillMaxWidth().padding(top = Dimens.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        if (listCount >= listCap) {
            Text(
                text = stringResource(Res.string.library_lists_cap, listCap.withThousandsSeparators()),
                style = productType.meta,
                color = textMuted,
                textAlign = TextAlign.Center,
            )
        } else {
            TonalButton(onClick = onNewList, modifier = Modifier.fillMaxWidth()) {
                Icon(Plus, contentDescription = null, modifier = Modifier.size(NewListIconSize))
                Text(
                    text = stringResource(Res.string.library_new_list),
                    style = productType.label,
                    modifier = Modifier.padding(start = Dimens.space2),
                )
            }
        }
        Text(
            text = stringResource(Res.string.library_lists_caption),
            style = productType.meta,
            color = textMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview
@Composable
internal fun LibraryListCardDarkPreview() {
    BraindanceTheme {
        Column(
            Modifier.padding(Dimens.space4).height(240.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            LibraryListCard(ListSummary("a", "Co-op nights", null, PREVIEW_GAMES, emptyList()), onClick = {})
            LibraryListsFooter(listCount = 1, listCap = 50, onNewList = {})
        }
    }
}

@Preview
@Composable
internal fun LibraryListCardLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            LibraryListCard(ListSummary("b", "Roguelikes with a very long name that goes on", null, 1, emptyList()), {})
            LibraryListsFooter(listCount = 50, listCap = 50, onNewList = {})
        }
    }
}
