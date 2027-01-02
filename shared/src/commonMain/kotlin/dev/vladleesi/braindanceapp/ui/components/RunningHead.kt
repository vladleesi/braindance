// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.heroDivider
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible

private val StrapToRule = 14.dp
private val RuleMinWidth = Dimens.space4

/**
 * The first thing on a page without a picture hero: a strap line in spaced capitals and a 2 dp rule that fills the
 * row. A main page gives a short kicker, such as "From your sources". A deeper page gives the page above it with
 * [onClick], which leads there. [onHero] is for the Ink banner, which looks the same in both themes. [actions] sit
 * between the words and the rule, such as the buttons that change a month.
 *
 * Screen readers get [text] as it is written, not its capitals. It is no heading, since the page has its title.
 */
@Composable
internal fun RunningHead(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onHero: Boolean = false,
    actions: @Composable (RowScope.() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StrapToRule),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            style = productType.strap,
            color = if (onHero) heroTextMuted else textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .leaveRoomFor(StrapToRule + RuleMinWidth)
                    .then(
                        if (onClick == null) {
                            Modifier
                        } else {
                            // The row stays as high as the words. Compose widens a press to the 48 dp target itself.
                            Modifier
                                .focusRing(interactionSource.isFocusVisible(), CornerShapes.small)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onClick,
                                )
                        },
                    ).clearAndSetSemantics { this.text = AnnotatedString(text) },
        )
        actions?.invoke(this)
        Box(Modifier.weight(1f).height(Dimens.micro).background(if (onHero) heroDivider else line))
    }
}

/** Takes the width it needs, less [reserved], so the words are cut before the rule after them disappears. */
private fun Modifier.leaveRoomFor(reserved: Dp): Modifier =
    layout { measurable, constraints ->
        val widest = (constraints.maxWidth - reserved.roundToPx()).coerceAtLeast(0)
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = widest))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

@Preview(widthDp = 360)
@Composable
internal fun RunningHeadPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            RunningHead(text = "Browse the catalogue")
            RunningHead(text = "Home", onClick = {})
        }
    }
}
