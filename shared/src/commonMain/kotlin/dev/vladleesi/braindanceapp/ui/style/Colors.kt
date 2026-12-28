// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.Colors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val brandInk = Color(0xFF0A0D14)
val brandWhite = Color(0xFFF4F6FA)
val brandGrey = Color(0xFFA9B1C2)
val brandNavy = Color(0xFF202A45)
val trailCyan = Color(0xFF22E4FF)
val trailMagenta = Color(0xFFFF2E88)
val trailYellow = Color(0xFFFFEE0A)

// The status colors: the only red and green the app uses. Red follows the design, lighter on dark and deeper on light,
// and green is the same in both themes.
val dangerRedDark = Color(0xFFFF7A7A)
val dangerRedLight = Color(0xFFC42B3A)
val digitalGreen = Color(0xFF009F6B)
val focus = trailCyan
val brandTrail = listOf(trailCyan, trailMagenta, trailYellow)

val hero = brandInk
val heroText = brandWhite
val heroTextMuted = brandGrey
val heroLine = Color(0xFF39414F)
val heroControl = Color(0xFF1B202B)
internal val heroDivider: Color get() = DarkAppColors.line

// Fixed artwork and media colors; existing brand assets share these aliases.
val void = brandInk
val ghost = brandWhite
val slate = brandNavy
val neonCyan = trailCyan
val hotMagenta = trailMagenta
val signalYellow = trailYellow
val onMedia = heroText
val black = Color(0xFF000000)
val overlayWhiteWith80Alpha = Color(0xCCFFFFFF)
val overlayBlackWith70Alpha = Color(0xB2000000)
val overlayBlackWith80Alpha = Color(0xCC000000)

private const val MASCOT_SHADOW_ALPHA_LIGHT = 0.14f

/** The shadow on the ground under BD, the mascot. */
internal val mascotShadow: Color
    @Composable @ReadOnlyComposable
    get() = if (LocalAppColors.current.isLight) brandInk.copy(alpha = MASCOT_SHADOW_ALPHA_LIGHT) else brandNavy

/** The plate a picture box shows when its picture cannot be shown: three quiet tones and the marks over them. */
@Immutable
class PlateTones(
    val a: Color,
    val b: Color,
    val c: Color,
    val mark: Color,
)

val plateTonesDark = PlateTones(Color(0xFF1B202B), Color(0xFF202A45), Color(0xFF161A23), Color(0xFF3D4558))
val plateTonesLight = PlateTones(Color(0xFFE8EBF1), Color(0xFFDCE2F0), Color(0xFFF1F3F7), Color(0xFFB4BDCD))

// Google's sign-in button, whose colors Google's branding guidelines fix: its light button in the light theme and its
// dark button in the dark theme.
val googleLightFill = Color(0xFFFFFFFF)
val googleLightStroke = Color(0xFF747775)
val googleLightText = Color(0xFF1F1F1F)
val googleDarkFill = Color(0xFF131314)
val googleDarkStroke = Color(0xFF8E918F)
val googleDarkText = Color(0xFFE3E3E3)

private const val SELECTION_BACKGROUND_ALPHA = 0.45f

@Immutable
@Suppress("LongParameterList")
class AppColors(
    val isLight: Boolean,
    val canvas: Color,
    val chrome: Color,
    val chromeLine: Color,
    val surface: Color,
    val control: Color,
    val line: Color,
    // Hairlines between rows and sections: a step stronger than [line], which also outlines tags and badges.
    val divider: Color,
    val text: Color,
    val textMuted: Color,
    val inverse: Color,
    val inverseText: Color,
    val shimmer: Color,
    val disabledText: Color,
    val disabledFill: Color,
    // Errors and destructive actions, and what succeeded. They are the one place color carries meaning besides the
    // trail. Red is set per theme and is at least 4.5:1 as text on both. Green is one fixed color, at least 4.5:1 on
    // dark and 3:1 at most on light, so pair it with an icon there and keep it to messages, icons, outlines, and
    // fills. [onDanger] and [onSuccess] are the labels on a fill.
    val danger: Color,
    val onDanger: Color,
    val success: Color,
    val onSuccess: Color,
) {
    val navBar: Color get() = chrome
    val background: Color get() = canvas
    val secondary: Color get() = control
    val secondaryVariant: Color get() = line
    val tonal: Color get() = control
    val foreground: Color get() = text
    val secondaryText: Color get() = textMuted
    val mutedText: Color get() = textMuted
    val accent: Color get() = text
    val error: Color get() = danger
    val pinkText: Color get() = text
    val positive: Color get() = success
}

val DarkAppColors =
    AppColors(
        isLight = false,
        canvas = brandInk,
        chrome = Color(0xFF070A10),
        chromeLine = Color(0xFF070A10),
        surface = Color(0xFF12161F),
        control = heroControl,
        line = Color(0xFF262C39),
        divider = Color(0xFF38404E),
        text = brandWhite,
        textMuted = brandGrey,
        inverse = brandWhite,
        inverseText = brandInk,
        shimmer = Color(0xFF2C3342),
        disabledText = brandWhite.copy(alpha = 0.38f),
        disabledFill = brandWhite.copy(alpha = 0.12f),
        danger = dangerRedDark,
        onDanger = brandInk,
        success = digitalGreen,
        onSuccess = brandInk,
    )

val LightAppColors =
    AppColors(
        isLight = true,
        canvas = brandWhite,
        chrome = Color.White,
        chromeLine = Color(0xFFE1E5EC),
        surface = Color.White,
        control = Color(0xFFE8EBF1),
        line = Color(0xFFD5DAE3),
        divider = Color(0xFFC2C8D4),
        text = brandInk,
        textMuted = Color(0xFF586174),
        inverse = brandInk,
        inverseText = brandWhite,
        shimmer = Color(0xFFE3E4E8),
        disabledText = Color(0xFF8E9093),
        disabledFill = Color(0xFFE2E2E3),
        danger = dangerRedLight,
        onDanger = Color.White,
        success = digitalGreen,
        onSuccess = brandInk,
    )

/**
 * The current theme's colors, which [BraindanceTheme] provides. Static, since the theme changes rarely: reading it
 * costs no tracking, and a change recomposes everything anyway. Outside the theme, as in a bare preview, it is dark.
 */
val LocalAppColors = staticCompositionLocalOf { DarkAppColors }

// The roles, read in composition. Code that draws or builds brushes outside composition reads them first and passes
// the colors in, or reads LocalAppColors from a Modifier.Node.
val canvas: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.canvas
val chrome: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.chrome
val chromeLine: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.chromeLine
val control: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.control
val line: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.line
val text: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.text
val textMuted: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.textMuted
val inverse: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.inverse
val inverseText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.inverseText
val navBar: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.navBar
val background: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.background
val surface: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.surface
val secondary: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.secondary
val secondaryVariant: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.secondaryVariant
val tonal: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.tonal
val shimmer: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.shimmer
val divider: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.divider
val foreground: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.foreground
val secondaryText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.secondaryText
val mutedText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.mutedText
val disabledText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.disabledText
val disabledFill: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.disabledFill
val danger: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.danger
val onDanger: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.onDanger
val success: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.success
val onSuccess: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.onSuccess
val accent: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.accent
val error: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.error
val pinkText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.pinkText
val positive: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.positive

/** Material's colors from the roles, for the Material components the app uses. */
internal fun AppColors.toMaterialColors(): Colors =
    Colors(
        primary = background,
        primaryVariant = background,
        secondary = secondary,
        secondaryVariant = secondaryVariant,
        // The canvas every screen shows; NavigationScaffold paints it once. The chrome paints navBar itself.
        background = background,
        surface = surface,
        error = error,
        onPrimary = foreground,
        onSecondary = foreground,
        onBackground = foreground,
        onSurface = foreground,
        onError = surface,
        isLight = isLight,
    )

internal fun AppColors.toTextSelectionColors(): TextSelectionColors =
    TextSelectionColors(
        handleColor = foreground,
        backgroundColor = foreground.copy(alpha = SELECTION_BACKGROUND_ALPHA),
    )
