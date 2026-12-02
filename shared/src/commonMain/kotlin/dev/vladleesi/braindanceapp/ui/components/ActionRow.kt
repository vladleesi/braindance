// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import Github
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.navigation.externalLink
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible

private val IconTileSize = 40.dp
private val IconSize = 20.dp
private val EndMarkSize = 16.dp

/** A hairline between two rows on a card, starting [inset] from the start edge. */
@Composable
fun LinkDivider(inset: Dp = Dimens.space4) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(Dimens.one)
            .background(divider),
    )
}

/**
 * A full-width pressable row: an optional icon tile, a [title] with [supportingText] under it, and, when [external],
 * an arrow that says the page opens outside the app. Hover and keyboard focus
 * fill it with the control color, and it is at least 44 dp tall. With [filled] it sits on its own surface card, for
 * rows that stand alone in a grid. On the Web an external row is also a real link, so it opens in a new tab.
 */
@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    icon: ImageVector? = null,
    external: Boolean = true,
    filled: Boolean = false,
    minHeight: Dp = Dimens.touchMin,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused = interactionSource.isFocusVisible()
    val shape = if (filled) CornerShapes.row else CornerShapes.small
    val base = if (filled) surface else Color.Transparent
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .focusRing(focused, shape)
                .clip(shape)
                .background(if (hovered || focused) control else base)
                .pointerHoverIcon(PointerIcon.Hand)
                .then(if (external) Modifier.externalLink(onClick) else Modifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ).padding(
                    horizontal = Dimens.space4,
                    vertical = if (filled) Dimens.space3 + Dimens.micro else Dimens.space2 - Dimens.micro,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (filled) Dimens.space3 + Dimens.micro else Dimens.space3),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.size(IconTileSize).background(control, CornerShapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = text, modifier = Modifier.size(IconSize))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro / 2)) {
            Text(
                text = title,
                style =
                    productType.label.copy(
                        fontWeight =
                            if (icon !=
                                null
                            ) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Medium
                            },
                    ),
                color = text,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = productType.caption,
                    color = textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (external) {
            Icon(ArrowUpRight, contentDescription = null, tint = textMuted, modifier = Modifier.size(EndMarkSize))
        }
    }
}

@Preview
@Composable
internal fun ActionRowPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            ActionRow(title = "Star on GitHub", supportingText = "Braindance is open source", icon = Github, onClick = {
            }, filled = true)
            ActionRow(title = "Contact support", supportingText = "support@example.com", onClick = {})
            Box(Modifier.fillMaxWidth())
        }
    }
}
