// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.ui.style.text as textColor

private val ExternalIconSize = 14.dp

/**
 * A card with a title over data: bars, a definition list, link pills. It is filled with the surface color and never
 * outlined. Its padding is 20 dp, with 14 dp between its items.
 */
@Composable
fun InfoCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.large)
                .padding(Dimens.space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.space4 - Dimens.micro),
    ) {
        Text(
            text = title,
            style = productType.h3Mobile,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/**
 * A pill that opens a link: a [control]-filled one with an arrow for external destinations, or an [outlined] one for
 * community links that follow other links. Pills are 44 dp tall, so a touch target is never under 44 dp.
 */
@Composable
fun LinkPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    external: Boolean = !outlined,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val ink = textColor
    Row(
        modifier =
            modifier
                .heightIn(min = Dimens.touchMin)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .clip(CornerShapes.pill)
                .then(
                    if (outlined) {
                        Modifier.border(
                            Dimens.one,
                            line,
                            CornerShapes.pill,
                        )
                    } else {
                        Modifier.background(control)
                    },
                ).clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ).pointerHoverIcon(PointerIcon.Hand)
                .padding(
                    start = if (outlined) Dimens.space3 + Dimens.micro else Dimens.space4,
                    end = if (external || outlined) Dimens.space3 + Dimens.micro else Dimens.space4,
                ),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space1 + Dimens.micro),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = if (outlined) productType.meta else productType.label,
            color = ink,
            maxLines = 1,
        )
        if (external) {
            Icon(ArrowUpRight, contentDescription = null, modifier = Modifier.size(ExternalIconSize), tint = ink)
        }
    }
}

@Preview
@Composable
internal fun InfoCardPreview() {
    BraindanceTheme {
        Column(Modifier.background(background).padding(Dimens.space4)) {
            InfoCard(title = "Where to buy") {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                    LinkPill(text = "Steam", onClick = {})
                    LinkPill(text = "Discord", onClick = {}, outlined = true)
                }
            }
        }
    }
}
