// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.LocalContentColor
import androidx.compose.material.LocalRippleConfiguration
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RippleConfiguration
import androidx.compose.material.Shapes
import androidx.compose.material.ripple
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import org.jetbrains.compose.resources.Font

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun BraindanceTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkAppColors else LightAppColors
    val shapes =
        Shapes(
            // Material buttons and chips use the small shape; cards, sheets, and dialogs use medium and large.
            small = CornerShapes.pill,
            medium = CornerShapes.large,
            large = CornerShapes.large,
        )
    val fonts = FontFamily(AppFonts.map { font -> Font(font.resource, font.weight) })
    val typography = remember(fonts, colors) { buildTypography(fonts, colors) }

    MaterialTheme(
        colors = remember(colors) { colors.toMaterialColors() },
        typography = typography,
        shapes = shapes,
    ) {
        CompositionLocalProvider(
            values =
                arrayOf(
                    LocalAppColors provides colors,
                    LocalProductType provides remember(fonts, colors) { ProductType(fonts, colors.text) },
                    // Text and icons without a color of their own take the theme's.
                    LocalContentColor provides colors.foreground,
                    LocalTextSelectionColors provides remember(colors) { colors.toTextSelectionColors() },
                    // Compose Web focuses a component on every click, so the ripple's focus highlight would stay on
                    // whatever was clicked last. It shows only for keyboard focus instead, like the focus ring.
                    LocalIndication provides AppIndication,
                    LocalRippleConfiguration provides if (darkTheme) DefaultRipple else LightRipple,
                ),
            content = content,
        )
    }
}

private val AppIndication = FocusVisibleIndication(ripple())

// Material's state layers: hover 8%, press and focus 10%, drag 12%. The light palette keeps them at those strengths, a
// little under the library's own press strength, because anything weaker disappears on white cards and rows. The dark
// palette keeps the library's defaults.
private const val LIGHT_PRESSED_RIPPLE_ALPHA = 0.10f
private const val LIGHT_HOVERED_RIPPLE_ALPHA = 0.10f

// Hover on the dark theme must be seen on the 12% neutral controls, so it is stronger than the library default.
private const val DARK_PRESSED_RIPPLE_ALPHA = 0.16f
private const val DARK_HOVERED_RIPPLE_ALPHA = 0.10f
private const val DARK_FOCUSED_RIPPLE_ALPHA = 0.12f
private const val DARK_DRAGGED_RIPPLE_ALPHA = 0.16f
private const val LIGHT_FOCUSED_RIPPLE_ALPHA = 0.10f
private const val LIGHT_DRAGGED_RIPPLE_ALPHA = 0.12f

@OptIn(ExperimentalMaterialApi::class)
private val DefaultRipple =
    RippleConfiguration(
        rippleAlpha =
            RippleAlpha(
                draggedAlpha = DARK_DRAGGED_RIPPLE_ALPHA,
                focusedAlpha = DARK_FOCUSED_RIPPLE_ALPHA,
                hoveredAlpha = DARK_HOVERED_RIPPLE_ALPHA,
                pressedAlpha = DARK_PRESSED_RIPPLE_ALPHA,
            ),
    )

@OptIn(ExperimentalMaterialApi::class)
private val LightRipple =
    RippleConfiguration(
        rippleAlpha =
            RippleAlpha(
                draggedAlpha = LIGHT_DRAGGED_RIPPLE_ALPHA,
                focusedAlpha = LIGHT_FOCUSED_RIPPLE_ALPHA,
                hoveredAlpha = LIGHT_HOVERED_RIPPLE_ALPHA,
                pressedAlpha = LIGHT_PRESSED_RIPPLE_ALPHA,
            ),
    )
