// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import Heart
import Plus
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronDown
import dev.vladleesi.braindanceapp.ui.style.icons.Play
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible

private val IconSize = 18.dp
private val ChevronSize = 16.dp

/**
 * One pill of your row in the Ink hero, 44 dp tall: the white one, which names where the game is for you and opens the
 * picker's statuses, and the tonal ones for the wishlist and the lists. An [icon] comes before the words, and
 * [chevron] after them marks a pill that opens something. [contentDescription] names it for screen readers when the
 * visible words say less. It uses the hero's colors in both themes and has no trail.
 */
@Composable
internal fun HeroPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    white: Boolean = false,
    chevron: Boolean = false,
    contentDescription: String? = null,
    role: Role = Role.Button,
    onClickLabel: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val content = if (white) hero else heroText
    val fill = if (white) heroText else heroControl
    Row(
        modifier =
            modifier
                .heightIn(min = Dimens.touchMin)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .clip(CornerShapes.pill)
                .background(fill)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = role,
                    onClickLabel = onClickLabel,
                    onClick = onClick,
                ).then(
                    if (contentDescription == null) {
                        Modifier
                    } else {
                        Modifier.semantics { this.contentDescription = contentDescription }
                    },
                ).pointerHoverIcon(PointerIcon.Hand)
                .padding(
                    start =
                        if (icon ==
                            null
                        ) {
                            Dimens.space4
                        } else {
                            Dimens.space3 + Dimens.micro
                        },
                    end = Dimens.space3 + Dimens.micro,
                ),
        horizontalArrangement = Arrangement.spacedBy(if (white) Dimens.space2 else Dimens.space2 - Dimens.micro),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (white) content else heroTextMuted,
                modifier = Modifier.size(IconSize),
            )
        }
        Text(
            text = text,
            style = productType.label.copy(fontWeight = if (white) FontWeight.SemiBold else FontWeight.Medium),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (chevron) {
            Icon(
                imageVector = ChevronDown,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(ChevronSize),
            )
        }
    }
}

@Preview
@Composable
internal fun HeroPillPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(hero).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                HeroPill("Add to collection", onClick = {}, icon = Plus, white = true, chevron = true)
                HeroPill("Wishlist", onClick = {}, icon = Heart)
                HeroPill("Add to list", onClick = {}, icon = Plus)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                HeroPill("Playing", onClick = {}, icon = Play, white = true, chevron = true)
                HeroPill("Completed", onClick = {}, icon = Check, white = true, chevron = true)
            }
        }
    }
}
