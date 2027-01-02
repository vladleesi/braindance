// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.material.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.poppins_bold
import dev.vladleesi.braindanceapp.resources.poppins_medium
import dev.vladleesi.braindanceapp.resources.poppins_regular
import dev.vladleesi.braindanceapp.resources.poppins_semibold
import dev.vladleesi.braindanceapp.utils.designLineHeight
import org.jetbrains.compose.resources.FontResource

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

private val DesignLineHeightStyle =
    LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)

private const val DISPLAY_TRACKING = -0.03
private const val HEADING_TRACKING = -0.02
private const val CARD_TRACKING = -0.01
private const val SCORE_TRACKING = -0.02
private const val STRAP_TRACKING = 0.16
private const val POSTER_TRACKING = -0.04
private const val NUMERAL_TRACKING = -0.03

@Immutable
internal class ProductType(
    private val family: FontFamily,
    // The color of every heading and number. Bold titles are the full text color, black in the light theme, whatever
    // the surrounding content color.
    private val ink: Color = Color.Unspecified,
) {
    val displayLg = style(48.sp, 1.05.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val display = style(44.sp, 1.1.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val title = style(32.sp, 1.15.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val titleMobile = style(28.sp, 1.18.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)

    // A game's title: 48 sp on tablets and wider, 40 sp past 40 characters, and 26 sp and 20 sp on phones.
    val gameTitleLong = style(40.sp, 1.05.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val gameTitleMobile = style(26.sp, 1.12.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val gameTitleMobileLong = style(20.sp, 1.12.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val homeTitleMobile = style(30.sp, 1.12.em, FontWeight.Bold, DISPLAY_TRACKING.em, ink)
    val pageTitleMobile = style(22.sp, 1.15.em, FontWeight.Bold, HEADING_TRACKING.em, ink)
    val h2 = style(22.sp, 1.3.em, FontWeight.Bold, HEADING_TRACKING.em, ink)
    val h2Mobile = style(20.sp, 1.3.em, FontWeight.Bold, HEADING_TRACKING.em, ink)
    val h3 = style(17.sp, 1.4.em, FontWeight.SemiBold, CARD_TRACKING.em, ink)
    val h3Mobile = style(16.sp, 1.4.em, FontWeight.SemiBold, CARD_TRACKING.em, ink)
    val body = style(16.sp, 1.7.em, FontWeight.Normal)
    val bodyMobile = style(15.sp, 1.65.em, FontWeight.Normal)
    val bodySmall = style(14.sp, 1.6.em, FontWeight.Normal)
    val label = style(14.sp, 1.4.em, FontWeight.Medium)
    val meta = style(13.sp, 1.5.em, FontWeight.Medium)
    val caption = style(12.sp, 1.4.em, FontWeight.Normal)

    // The strap line over a page or beside a rule, always in capitals.
    val strap = style(12.sp, 1.667.em, FontWeight.SemiBold, STRAP_TRACKING.em)

    // The poster headline of an Ink banner, always in italic capitals.
    val poster = style(44.sp, 0.94.em, FontWeight.Bold, POSTER_TRACKING.em).copy(fontStyle = FontStyle.Italic)

    // A number that stands alone, such as a count or a date, in the [size] of its place.
    fun numeral(size: TextUnit) =
        style(size, 1.em, FontWeight.Bold, NUMERAL_TRACKING.em, ink).copy(fontStyle = FontStyle.Italic)

    // Scores are bold italic numerals, synthesised since the app has no italic font file.
    val score = style(28.sp, 1.em, FontWeight.Bold, SCORE_TRACKING.em, ink).copy(fontStyle = FontStyle.Italic)
    val scoreMobile = style(26.sp, 1.em, FontWeight.Bold, SCORE_TRACKING.em, ink).copy(fontStyle = FontStyle.Italic)

    private fun style(
        size: TextUnit,
        lineHeight: TextUnit,
        weight: FontWeight,
        spacing: TextUnit = 0.em,
        color: Color = Color.Unspecified,
    ) = TextStyle(
        color = color,
        fontFamily = family,
        fontSize = size,
        lineHeight = designLineHeight(lineHeight.value),
        // Leading is split evenly above and below each line and the first line keeps its share, as in CSS.
        lineHeightStyle = DesignLineHeightStyle,
        fontWeight = weight,
        letterSpacing = spacing,
    )
}

internal fun buildTypography(
    fonts: FontFamily,
    colors: AppColors,
): Typography {
    val type = ProductType(fonts, colors.text)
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
