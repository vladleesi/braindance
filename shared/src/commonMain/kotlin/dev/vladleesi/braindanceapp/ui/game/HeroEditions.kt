// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_version_base
import dev.vladleesi.braindanceapp.resources.game_details_versions
import dev.vladleesi.braindanceapp.resources.hero_editions_more_description
import dev.vladleesi.braindanceapp.resources.hero_less
import dev.vladleesi.braindanceapp.resources.hero_more
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.EditionSize
import dev.vladleesi.braindanceapp.ui.components.EditionSizeCompact
import dev.vladleesi.braindanceapp.ui.components.EditionSizeWide
import dev.vladleesi.braindanceapp.ui.components.MorePill
import dev.vladleesi.braindanceapp.ui.components.text
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.COMPACT_SHOWN_EDITIONS
import dev.vladleesi.braindanceapp.utils.WIDE_SHOWN_EDITIONS
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.foldedChoices
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.smoothResize
import org.jetbrains.compose.resources.stringResource

private val EditionNameMaxWidth = 240.dp
private val EditionRing = 1.5.dp

// How long a pill that "+N more" opened takes to fade in: twice the web's 120 ms motion step, as there.
private const val REVEAL_MILLIS = 240

/**
 * A game's editions and updates as pills in the hero, one radio group named "Editions and updates". The chosen one is a
 * ring and cannot be pressed again. The others are filled and open their version. Two show on a phone and four in a
 * wide window, the version in view among them, and "+N more" opens the rest in place, with "Show less" last, and the
 * pills it opens fade in. A row that would hide only one pill folds nothing. It stays open through rotation, as the
 * other expanding controls do.
 * It is for the Ink hero, so it uses its colors in both themes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeroEditions(
    selector: VersionSelector,
    compact: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val options = selector.options
    val selectedIndex = options.indexOfFirst { it.id == selector.selectedId }
    val maxShown = if (compact) COMPACT_SHOWN_EDITIONS else WIDE_SHOWN_EDITIONS
    val folded = remember(options, maxShown, selectedIndex) { foldedChoices(options, maxShown, selectedIndex) }
    val hidden = options.size - folded.size
    val shown = if (expanded) options else folded
    val groupName = stringResource(Res.string.game_details_versions)
    val size = if (compact) EditionSizeCompact else EditionSizeWide
    FlowRow(
        modifier =
            modifier
                .semantics { contentDescription = groupName }
                .selectableGroup()
                .smoothResize(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        for (option in shown) {
            key(option.id) {
                EditionPill(
                    option = option,
                    year = selector.yearToTellApart(option),
                    selected = option.id == selector.selectedId,
                    size = size,
                    onSelect = { onSelect(option.id) },
                    modifier = if (hidden > 0 && option !in folded) Modifier.revealed() else Modifier,
                )
            }
        }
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
                        stringResource(Res.string.hero_editions_more_description, hidden)
                    },
                expanded = expanded,
                onClick = { expanded = !expanded },
                edition = size,
            )
        }
    }
}

/** Fades a pill that "+N more" opened in, so the row grows without a jump. With reduced motion it shows at once. */
@Composable
private fun Modifier.revealed(): Modifier {
    if (prefersReducedMotion()) return this
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(alpha) { alpha.animateTo(1f, tween(REVEAL_MILLIS)) }
    return graphicsLayer { this.alpha = alpha.value }
}

/** The word after an edition's name when it is not a plain edition, such as "Update". */
@Composable
private fun VersionOption.kindWord(): String? = kind.takeIf { it != GameKind.GAME && it != GameKind.EDITION }?.text()

@Composable
private fun EditionPill(
    option: VersionOption,
    year: Int?,
    selected: Boolean,
    size: EditionSize,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = option.label ?: stringResource(Res.string.game_details_version_base)
    // What follows the name: the kind of an update or add-on, and the year when another version has the same name.
    val detail = listOfNotNull(option.kindWord(), year?.toString()).joinToString(" ").takeIf { it.isNotEmpty() }
    val spoken = if (detail == null) name else "$name, $detail"
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            modifier
                .heightIn(min = size.height)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .clip(CornerShapes.pill)
                .then(
                    if (selected) {
                        Modifier.border(EditionRing, heroText, CornerShapes.pill)
                    } else {
                        Modifier.background(heroControl)
                    },
                ).selectable(
                    selected = selected,
                    enabled = !selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.RadioButton,
                    onClick = onSelect,
                ).semantics(mergeDescendants = true) { contentDescription = spoken }
                .pointerHoverIcon(if (selected) PointerIcon.Default else PointerIcon.Hand)
                .padding(horizontal = Dimens.space3 + Dimens.micro),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val label = productType.label.copy(fontSize = size.text)
        Text(
            text = name,
            style = label.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = heroText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = EditionNameMaxWidth),
        )
        if (detail != null) {
            Text(
                text = detail,
                style = label.copy(fontWeight = FontWeight.Normal),
                color = heroTextMuted,
                maxLines = 1,
            )
        }
    }
}

private val PreviewOptions =
    listOf(
        null to GameKind.GAME,
        "Deluxe Edition" to GameKind.EDITION,
        "Deluxe Edition" to GameKind.EDITION,
        "The Final Draft" to GameKind.UPDATE,
        "Collector's Edition" to GameKind.EDITION,
        "Anniversary Update" to GameKind.UPDATE,
        "Game of the Year Edition" to GameKind.EDITION,
    ).mapIndexed { index, (label, kind) -> VersionOption(index + 1, label, kind, year = PREVIEW_FIRST_YEAR + index) }

private const val PREVIEW_FIRST_YEAR = 2022
private const val PREVIEW_SELECTED_ID = 6

@Preview
@Composable
internal fun HeroEditionsPreview() {
    BraindanceTheme {
        Row(Modifier.background(hero).padding(Dimens.space4)) {
            HeroEditions(
                VersionSelector(PreviewOptions, selectedId = PREVIEW_SELECTED_ID),
                compact = false,
                onSelect = {},
            )
        }
    }
}
