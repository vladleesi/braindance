// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronRight
import dev.vladleesi.braindanceapp.ui.style.icons.User
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import androidx.compose.ui.semantics.text as spokenText

private val TileSize = 40.dp
private val TileIconSize = 20.dp
private val MarkSize = 18.dp
private val RowMinHeight = 52.dp

/** A strap line above a card, as Settings groups its rows: Account, Appearance, About, Community. */
@Composable
internal fun SettingsLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = productType.strap,
        color = textMuted,
        modifier =
            modifier.padding(horizontal = Dimens.space1).clearAndSetSemantics {
                heading()
                spokenText = AnnotatedString(text)
            },
    )
}

/** A card of rows on the `surface` fill, with a hairline between them. */
@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.large)
                .padding(horizontal = Dimens.space4, vertical = Dimens.space1),
    ) {
        content()
    }
}

/** The hairline between two rows of a [SettingsCard]. */
@Composable
internal fun SettingsRowDivider() {
    Box(Modifier.fillMaxWidth().height(Dimens.one).background(divider))
}

/**
 * A row that opens something: an optional icon tile, the [title] with [detail] under it, and at the end whatever
 * [trailing] draws, such as a chevron or the arrow of a page outside the app. At least 52 dp tall, and one pressable
 * with keyboard focus.
 */
@Composable
internal fun SettingsLinkRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: ImageVector? = null,
    trailing: @Composable () -> Unit = { SettingsChevron() },
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = if (icon != null) Dimens.space16 else RowMinHeight)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.small)
                .clip(CornerShapes.small)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ).padding(vertical = Dimens.space2 + Dimens.micro),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3 + Dimens.micro),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.size(TileSize).background(control, CornerShapes.row),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = textMuted, modifier = Modifier.size(TileIconSize))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style =
                    productType.label.copy(
                        fontWeight =
                            if (icon != null) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Medium
                            },
                    ),
                color = text,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = productType.meta.copy(fontWeight = FontWeight.Normal),
                    color = textMuted,
                )
            }
        }
        trailing()
    }
}

/** The chevron that ends a row that opens another page of the app. */
@Composable
internal fun SettingsChevron() {
    Icon(ChevronRight, contentDescription = null, tint = textMuted, modifier = Modifier.size(MarkSize))
}

@Preview
@Composable
internal fun SettingsPartsPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            SettingsLabel("Account")
            SettingsCard {
                SettingsLinkRow(
                    title = "Public profile",
                    detail = "Name, username, bio, who can see it",
                    icon = User,
                    onClick = {},
                )
                SettingsRowDivider()
                SettingsLinkRow(title = "About Braindance", onClick = {})
            }
        }
    }
}
