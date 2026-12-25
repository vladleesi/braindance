// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.ic_google_g
import dev.vladleesi.braindanceapp.ui.components.ButtonMinHeight
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import dev.vladleesi.braindanceapp.ui.style.googleDarkFill
import dev.vladleesi.braindanceapp.ui.style.googleDarkStroke
import dev.vladleesi.braindanceapp.ui.style.googleDarkText
import dev.vladleesi.braindanceapp.ui.style.googleLightFill
import dev.vladleesi.braindanceapp.ui.style.googleLightStroke
import dev.vladleesi.braindanceapp.ui.style.googleLightText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.painterResource

/**
 * Sign in with Google as Google's branding guidelines draw it: the standard "G" in its own colors, never recolored,
 * Google's light button in the light theme and its dark button in the dark theme (fill, 1 dp stroke, and text), and
 * 12 dp before the logo, 10 dp between the logo and [text], and 12 dp after. The pill and the height match the other
 * sign-in buttons, so every way to sign in has the same weight. The label is the app's own font.
 */
@Composable
internal fun GoogleSignInButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val light = LocalAppColors.current.isLight
    val fill = if (light) googleLightFill else googleDarkFill
    val textColor = if (light) googleLightText else googleDarkText
    Button(
        onClick = onClick,
        modifier =
            modifier
                .heightIn(min = ButtonMinHeight)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
        enabled = enabled,
        shape = CornerShapes.pill,
        border = BorderStroke(1.dp, if (light) googleLightStroke else googleDarkStroke),
        interactionSource = interactionSource,
        elevation = null,
        colors =
            ButtonDefaults.buttonColors(
                backgroundColor = fill,
                contentColor = textColor,
                disabledBackgroundColor = fill,
                disabledContentColor = textColor,
            ),
        contentPadding = PaddingValues(horizontal = Dimens.space3, vertical = Dimens.space2),
    ) {
        // Disabled, the logo and the label fade together, so the logo keeps its colors.
        Row(
            horizontalArrangement = Arrangement.spacedBy(GoogleLogoGap),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
        ) {
            Image(
                painter = painterResource(Res.drawable.ic_google_g),
                contentDescription = null,
                modifier = Modifier.size(GoogleLogoSize),
            )
            Text(
                text = text,
                // Google's 14 dp Medium label, the same type as the other sign-in buttons.
                style = productType.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val GoogleLogoSize = 20.dp
private val GoogleLogoGap = 10.dp
private const val DISABLED_ALPHA = 0.38f

@Preview
@Composable
internal fun GoogleSignInButtonPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        listOf(false, true).forEach { dark ->
            BraindanceTheme(darkTheme = dark) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                    modifier = Modifier.padding(Dimens.space4),
                ) {
                    GoogleSignInButton("Continue with Google", onClick = {}, modifier = Modifier.fillMaxWidth())
                    GoogleSignInButton("Continue with Google", onClick = {}, enabled = false)
                }
            }
        }
    }
}
