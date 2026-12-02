// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.style.AppColors
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.DarkAppColors
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.LightAppColors
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.stringResource

private const val MINI_TILES = 3
private const val MINI_TILES_COMPACT = 2
private const val MINI_BAR_FRACTION = 0.7f
private val PreviewHeightDesktop = 120.dp
private val PreviewHeightCompact = 132.dp
private val RadioSize = 18.dp
private val RadioDotSize = 8.dp
private val SidebarStripWidth = 14.dp
private val MiniCardHeight = 22.dp

/**
 * Light, System and Dark as three preview cards in a radio group: a miniature of the app in each theme, System showing
 * both halves, then a radio dot and the name. The selected card gets the trail around its preview and a filled radio;
 * choosing applies at once, so there is no Save button.
 */
@Composable
fun ThemePicker(
    selectedMode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val desktop = desktopLayout() != null
    Row(
        // Room on the right and below for the selected card's trail.
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    end = Dimens.trailMd * 3,
                    bottom = Dimens.trailMd * 3,
                ).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space4 else Dimens.space3),
    ) {
        ThemeMode.entries.forEach { mode ->
            ThemeOption(
                mode = mode,
                selected = mode == selectedMode,
                onSelect = { onSelect(mode) },
                compact = !desktop,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeOption(
    mode: ThemeMode,
    selected: Boolean,
    onSelect: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier =
            modifier
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.row)
                .pointerHoverIcon(PointerIcon.Hand)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.RadioButton,
                    onClick = onSelect,
                ),
        verticalArrangement = Arrangement.spacedBy(if (compact) Dimens.space2 + Dimens.micro else Dimens.space3),
        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(if (compact) PreviewHeightCompact else PreviewHeightDesktop)
                    .echoTrail(Dimens.trailMd, Dimens.radiusLg, visible = selected)
                    .clip(CornerShapes.row)
                    .indication(interactionSource, LocalIndication.current)
                    .border(Dimens.one, line, CornerShapes.row),
        ) {
            when (mode) {
                ThemeMode.Light -> Miniature(LightAppColors, compact, Modifier.weight(1f))
                ThemeMode.Dark -> Miniature(DarkAppColors, compact, Modifier.weight(1f))
                ThemeMode.System -> {
                    Miniature(LightAppColors, compact, Modifier.weight(1f))
                    Miniature(DarkAppColors, compact, Modifier.weight(1f))
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) Dimens.space2 else Dimens.space3 - Dimens.micro),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Radio(selected)
            Text(
                text = stringResource(mode.label),
                style =
                    (if (compact) productType.meta else productType.label)
                        .copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = text,
            )
        }
    }
}

/** A miniature of the app in [palette]: a sidebar strip, a bar, an Ink hero and a row of cards. */
@Composable
private fun Miniature(
    palette: AppColors,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    // The light theme's chrome is white, which would vanish on its canvas, so the miniature shows its edge color.
    val chromeColor = if (palette.isLight) palette.chromeLine else palette.chrome
    val tileCount = if (compact) MINI_TILES_COMPACT else MINI_TILES
    Row(
        modifier = modifier.fillMaxHeight().background(palette.canvas).padding(if (compact) Dimens.space2 else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!compact) {
            Box(Modifier.fillMaxHeight().width(SidebarStripWidth).background(chromeColor, RoundedCornerShape(4.dp)))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(
                        MINI_BAR_FRACTION,
                    ).height(8.dp)
                    .background(palette.control, RoundedCornerShape(4.dp)),
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(hero, RoundedCornerShape(6.dp))
                    .border(Dimens.one, palette.control, RoundedCornerShape(6.dp)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)) {
                repeat(tileCount) {
                    Box(
                        Modifier
                            .weight(
                                1f,
                            ).height(MiniCardHeight)
                            .background(palette.control, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun Radio(selected: Boolean) {
    Box(
        modifier = Modifier.size(RadioSize).border(Dimens.micro, if (selected) text else line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(RadioDotSize).background(text, CircleShape))
    }
}

@Preview(widthDp = 640)
@Composable
internal fun ThemePickerPreview() {
    BraindanceTheme {
        ThemePicker(selectedMode = ThemeMode.System, onSelect = {}, modifier = Modifier.padding(Dimens.space4))
    }
}
