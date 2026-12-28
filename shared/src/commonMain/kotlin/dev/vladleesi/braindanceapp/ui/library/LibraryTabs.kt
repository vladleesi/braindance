// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_name_with_count
import dev.vladleesi.braindanceapp.resources.library_tab_collection
import dev.vladleesi.braindanceapp.resources.library_tab_lists
import dev.vladleesi.braindanceapp.resources.library_tab_wishlist
import dev.vladleesi.braindanceapp.ui.components.Chip
import dev.vladleesi.braindanceapp.ui.components.scrollThroughGutter
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.stringResource

private val CountSize = 15.sp
private const val PREVIEW_TOTAL = 1234
private const val PREVIEW_WISHLIST = 12
private const val PREVIEW_PLAYING = 3

/** The name of a tab: Collection, Wishlist or Lists. */
@Composable
private fun LibraryTab.label(): String =
    stringResource(
        when (this) {
            LibraryTab.Collection -> Res.string.library_tab_collection
            LibraryTab.Wishlist -> Res.string.library_tab_wishlist
            LibraryTab.Lists -> Res.string.library_tab_lists
        },
    )

/** "{name}, {count}", or the name alone while the count is not known. */
@Composable
internal fun namedWithCount(
    name: String,
    count: Int?,
): String =
    if (count == null) {
        name
    } else {
        stringResource(Res.string.library_name_with_count, name, count.withThousandsSeparators())
    }

/**
 * The tabs as a tonal track of equal segments, the selected one a filled pill. A label that does not fit its third, as
 * at large text or on a narrow phone, widens its segment and the track scrolls sideways, so "Collection 1,234" never
 * clips. Each segment is a Tab named "{name}, {count}".
 */
@Composable
internal fun LibraryTabs(
    selected: LibraryTab,
    counts: Map<LibraryTab, Int?>,
    onSelect: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.clip(CornerShapes.pill).background(control, CornerShapes.pill)) {
        val equalWidth = (maxWidth - Dimens.micro * 2) / LibraryTab.entries.size
        val scroll = rememberScrollState()
        // Where each segment is in the track, so a track that scrolls, as at large text, shows the chosen one.
        val segments = remember { mutableMapOf<LibraryTab, Pair<Float, Int>>() }
        val viewportWidth = with(LocalDensity.current) { maxWidth.roundToPx() }
        LaunchedEffect(selected, viewportWidth) {
            withFrameNanos { }
            val (start, width) = segments[selected] ?: return@LaunchedEffect
            scroll.animateScrollTo((start + width / 2 - viewportWidth / 2).toInt().coerceIn(0, scroll.maxValue))
        }
        Row(modifier = Modifier.horizontalScroll(scroll).selectableGroup().padding(Dimens.micro)) {
            for (tab in LibraryTab.entries) {
                val name = tab.label()
                val count = counts[tab]
                val named = namedWithCount(name, count)
                val isSelected = tab == selected
                val interactionSource = remember { MutableInteractionSource() }
                Row(
                    modifier =
                        Modifier
                            .onPlaced { place -> segments[tab] = place.positionInParent().x to place.size.width }
                            .widthIn(min = equalWidth)
                            .heightIn(min = Dimens.touchMin)
                            .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                            .clip(CornerShapes.pill)
                            .background(if (isSelected) inverse else control)
                            .selectable(
                                selected = isSelected,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(tab) },
                            ).pointerHoverIcon(PointerIcon.Hand)
                            .clearAndSetSemantics { contentDescription = named }
                            .padding(horizontal = Dimens.space3),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space1, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = name,
                        style =
                            productType.meta.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        color = if (isSelected) inverseText else foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                    if (count != null) {
                        Text(
                            text = count.withThousandsSeparators(),
                            style = productType.numeral(CountSize),
                            color = if (isSelected) inverseText else textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The sections the Collection tab's chips choose from: every game, then each status. */
internal val CollectionSections: List<LibrarySection> =
    listOf(
        LibrarySection.All,
        LibrarySection.Playing,
        LibrarySection.Completed,
        LibrarySection.Backlog,
        LibrarySection.Paused,
        LibrarySection.Dropped,
    )

/**
 * The chips of the Collection tab: radio buttons that scroll sideways, the selected one filled and checked, each named
 * "{name}, {count}". They run edge to edge, through the gutter the page's [parentInset] leaves.
 */
@Composable
internal fun LibraryChips(
    selected: LibrarySection,
    counts: Map<LibrarySection, Int?>,
    onSelect: (LibrarySection) -> Unit,
    parentInset: Dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.scrollThroughGutter(rememberScrollState(), parentInset).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        for (section in CollectionSections) {
            val name = section.label()
            val count = counts[section]
            Chip(
                text = name,
                selected = section == selected,
                onClick = { onSelect(section) },
                role = Role.RadioButton,
                accessibleText = namedWithCount(name, count),
                count = count,
            )
        }
    }
}

/** The collection chips' counts from the overview, each null while it is not known. */
internal fun sectionCounts(
    collectionTotal: Int?,
    statusCounts: Map<LibraryStatus, Int>?,
): Map<LibrarySection, Int?> =
    CollectionSections.associateWith { section ->
        if (section == LibrarySection.All) collectionTotal else statusCounts?.get(section.status())
    }

@Preview
@Composable
internal fun LibraryTabsDarkPreview() {
    BraindanceTheme {
        Box(Modifier.padding(Dimens.space4)) {
            LibraryTabs(
                selected = LibraryTab.Collection,
                counts = mapOf(LibraryTab.Collection to PREVIEW_TOTAL, LibraryTab.Wishlist to PREVIEW_WISHLIST),
                onSelect = {},
            )
        }
    }
}

@Preview
@Composable
internal fun LibraryChipsLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Box(Modifier.padding(Dimens.space4)) {
            LibraryChips(
                parentInset = Dimens.space4,
                selected = LibrarySection.Playing,
                counts =
                    sectionCounts(
                        PREVIEW_TOTAL,
                        mapOf(
                            LibraryStatus.Playing to PREVIEW_PLAYING,
                            LibraryStatus.Completed to PREVIEW_WISHLIST,
                        ),
                    ),
                onSelect = {},
            )
        }
    }
}
