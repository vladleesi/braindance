// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible

private val TrackWidth = 52.dp
private val TrackHeight = 32.dp
private val TrackPadding = 3.dp
private val ThumbSize = 26.dp

/**
 * A 52 by 32 switch for a setting that applies at once. On is the inverse fill with the thumb at the end, off is the
 * control fill with the thumb at the start, so the position says the state as well as the colour. The caller owns
 * [checked], so a switch whose save fails simply goes back. The press area is at least 44 dp tall and the switch is
 * announced with the role of a switch, named by whoever labels it.
 */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) TrackWidth - ThumbSize - TrackPadding * 2 else 0.dp,
        animationSpec = if (prefersReducedMotion()) snap() else tween(Dimens.MOTION_MILLIS),
        label = "switchThumb",
    )
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = TrackWidth, minHeight = Dimens.touchMin)
                .pointerHoverIcon(PointerIcon.Hand)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(TrackWidth, TrackHeight)
                    .focusRing(interactionSource.isFocusVisible(), CircleShape)
                    .background(if (checked) inverse else control, CircleShape)
                    .padding(TrackPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .size(ThumbSize)
                    .background(if (checked) inverseText else textMuted, CircleShape),
            )
        }
    }
}

@Preview
@Composable
internal fun SwitchPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                Switch(checked = false, onCheckedChange = {})
                Switch(checked = true, onCheckedChange = {})
            }
        }
    }
}
