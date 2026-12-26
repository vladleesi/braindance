// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroLine
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.productType

private val PillHeight = 24.dp

/** An edition pill's height and label size: 40 dp and 14 sp on a phone, 36 dp and 13 sp from a tablet up. */
internal class EditionSize(
    val height: Dp,
    val text: TextUnit,
)

internal val EditionSizeCompact = EditionSize(40.dp, 14.sp)
internal val EditionSizeWide = EditionSize(36.dp, 13.sp)
private val PillSidePadding = 9.dp

/**
 * The outlined pill a game hero's lists line and editions use when they outgrow their line. It reads "+N more" and,
 * once it has opened the rest, "Show less". The lists line's is 24 dp tall, and the editions' ([edition]) takes its
 * pills' height, 40 dp on a phone and 36 dp from a tablet up. Platforms draw their own inline pill in `PlatformFact`.
 * It is for the Ink hero, so it uses its colors in both themes. [actionLabel] is what a screen reader says it does,
 * such as "Show 3 more lists". Its frame stays 44 dp tall for a finger without making the line taller.
 */
@Composable
internal fun MorePill(
    text: String,
    actionLabel: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    edition: EditionSize? = null,
) {
    val height = edition?.height ?: PillHeight
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            modifier
                .heightIn(min = Dimens.touchMin)
                .clickable(
                    interactionSource = interactionSource,
                    // The taller frame only takes the press. The pill inside shows it, in its own shape.
                    indication = null,
                    role = Role.Button,
                    onClickLabel = actionLabel,
                    onClick = onClick,
                ).semantics {
                    // Screen readers say whether it is open, through the action it offers.
                    if (expanded) {
                        collapse {
                            onClick()
                            true
                        }
                    } else {
                        expand {
                            onClick()
                            true
                        }
                    }
                },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .height(height)
                    .defaultMinSize(minWidth = Dimens.space8)
                    .clip(CornerShapes.pill)
                    .indication(interactionSource, LocalIndication.current)
                    .border(Dimens.one, heroLine, CornerShapes.pill)
                    .padding(horizontal = if (edition != null) Dimens.space3 + Dimens.micro else PillSidePadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style =
                    productType.caption.copy(
                        fontSize = edition?.text ?: TextUnit.Unspecified,
                        fontWeight = if (edition != null) FontWeight.Medium else FontWeight.SemiBold,
                    ),
                color = heroText,
                maxLines = 1,
            )
        }
    }
}

@Preview
@Composable
internal fun MorePillPreview() {
    BraindanceTheme {
        Row(
            modifier = Modifier.background(hero).padding(Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            MorePill(text = "+2 more", actionLabel = "Show 2 more lists", expanded = false, onClick = {})
            MorePill(text = "Show less", actionLabel = "Show less", expanded = true, onClick = {})
            MorePill(
                text = "+3 more",
                actionLabel = "Show 3 more editions",
                expanded = false,
                onClick = {},
                edition = EditionSizeWide,
            )
        }
    }
}
