// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.LocalContentColor
import androidx.compose.material.LocalRippleConfiguration
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RippleConfiguration
import androidx.compose.material.Shapes
import androidx.compose.material.Typography
import androidx.compose.material.ripple
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.poppins_bold
import dev.vladleesi.braindanceapp.resources.poppins_medium
import dev.vladleesi.braindanceapp.resources.poppins_regular
import dev.vladleesi.braindanceapp.resources.poppins_semibold
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource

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
                    LocalProductType provides remember(fonts) { ProductType(fonts) },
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
private const val LIGHT_HOVERED_RIPPLE_ALPHA = 0.08f
private const val LIGHT_FOCUSED_RIPPLE_ALPHA = 0.10f
private const val LIGHT_DRAGGED_RIPPLE_ALPHA = 0.12f

@OptIn(ExperimentalMaterialApi::class)
private val DefaultRipple = RippleConfiguration()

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

/** A bundled font file and the weight the typography uses it for. */
internal class AppFont(
    val resource: FontResource,
    val weight: FontWeight,
)

/**
 * Only the weights the typography uses: the Web app downloads every listed font before it shows the first screen, and
 * waits for exactly these (see `WebAppHost`).
 */
internal val AppFonts =
    listOf(
        AppFont(Res.font.poppins_regular, FontWeight.Normal),
        AppFont(Res.font.poppins_medium, FontWeight.Medium),
        AppFont(Res.font.poppins_semibold, FontWeight.SemiBold),
        AppFont(Res.font.poppins_bold, FontWeight.Bold),
    )

internal val LocalProductType = staticCompositionLocalOf { ProductType(FontFamily.Default) }

internal val productType: ProductType
    @Composable @ReadOnlyComposable
    get() = LocalProductType.current

private const val DISPLAY_TRACKING = -0.03
private const val HEADING_TRACKING = -0.02
private const val CARD_TRACKING = -0.01

@Immutable
internal class ProductType(
    private val family: FontFamily,
) {
    val displayLg = style(48.sp, 1.05.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val display = style(44.sp, 1.1.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val title = style(32.sp, 1.15.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val titleMobile = style(28.sp, 1.1.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val longTitleMobile = style(26.sp, 1.12.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val homeTitleMobile = style(30.sp, 1.12.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val pageTitleMobile = style(22.sp, 1.15.em, FontWeight.Bold, HEADING_TRACKING.em)
    val h2 = style(22.sp, 1.3.em, FontWeight.Bold, HEADING_TRACKING.em)
    val h2Mobile = style(20.sp, 1.3.em, FontWeight.Bold, HEADING_TRACKING.em)
    val h3 = style(17.sp, 1.4.em, FontWeight.SemiBold, CARD_TRACKING.em)
    val h3Mobile = style(16.sp, 1.4.em, FontWeight.SemiBold, CARD_TRACKING.em)
    val body = style(16.sp, 1.7.em, FontWeight.Normal)
    val bodyMobile = style(15.sp, 1.65.em, FontWeight.Normal)
    val label = style(14.sp, 1.4.em, FontWeight.Medium)
    val meta = style(13.sp, 1.5.em, FontWeight.Medium)
    val caption = style(12.sp, 1.4.em, FontWeight.Normal)
    val score = style(28.sp, 1.1.em, FontWeight.Bold, DISPLAY_TRACKING.em)
    val scoreMobile = style(24.sp, 1.1.em, FontWeight.Bold, DISPLAY_TRACKING.em)

    private fun style(
        size: TextUnit,
        lineHeight: TextUnit,
        weight: FontWeight,
        spacing: TextUnit = 0.em,
    ) = TextStyle(
        fontFamily = family,
        fontSize = size,
        lineHeight = lineHeight,
        fontWeight = weight,
        letterSpacing = spacing,
    )
}

private fun buildTypography(
    fonts: FontFamily,
    colors: AppColors,
): Typography {
    val type = ProductType(fonts)
    return Typography(
        defaultFontFamily = fonts,
        h1 = type.title,
        h2 = type.h2,
        h3 = type.h2Mobile,
        h4 = type.h3,
        h5 = type.h3Mobile,
        h6 = type.label.copy(fontWeight = FontWeight.SemiBold),
        body1 = type.body,
        body2 = type.body,
        subtitle1 = type.label.copy(fontWeight = FontWeight.SemiBold),
        subtitle2 = type.label.copy(color = colors.textMuted),
        caption = type.caption.copy(color = colors.textMuted),
        button = type.label.copy(fontWeight = FontWeight.SemiBold),
        overline = type.caption.copy(fontSize = 11.sp, color = colors.textMuted),
    )
}
