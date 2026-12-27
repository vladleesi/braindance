// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import ChevronLeft
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalRippleConfiguration
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RippleConfiguration
import androidx.compose.material.Text
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.back_button_content_description
import dev.vladleesi.braindanceapp.resources.profile_settings
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.navBar
import org.jetbrains.compose.resources.stringResource

// Without actions, the title keeps the same end margin as its start margin beside the back button.
private val titleEndPaddingWithoutActions = 64.dp

// An icon button's 48 dp target insets its 24 dp icon by 12 dp; the end padding leaves that out of the page gutter, so
// the last icon lines up with the content's edge.
internal val topBarActionInset = Dimens.space3
private val BackIconSize = 20.dp

// A 44 dp circle inside a 48 dp touch target leaves 2 dp on each side, which the bar's padding takes out of the gutter.
private val CircleTouchInset = Dimens.micro

private const val LIGHT_ICON_LUMINANCE = 0.5f
private const val BACK_DARK_HIGHLIGHT_ALPHA = 0.18f
private const val BACK_DARK_PRESSED_RIPPLE_ALPHA = 0.30f

@OptIn(ExperimentalMaterialApi::class)
private val BackOnDarkRipple =
    RippleConfiguration(
        color = heroText,
        rippleAlpha =
            RippleAlpha(
                draggedAlpha = BACK_DARK_PRESSED_RIPPLE_ALPHA,
                focusedAlpha = BACK_DARK_HIGHLIGHT_ALPHA,
                hoveredAlpha = BACK_DARK_HIGHLIGHT_ALPHA,
                pressedAlpha = BACK_DARK_PRESSED_RIPPLE_ALPHA,
            ),
    )

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun TopAppBar(
    modifier: Modifier = Modifier,
    title: String = "",
    subtitle: String = "",
    titleColor: Color = foreground,
    titleStyle: TextStyle = MaterialTheme.typography.body2,
    // The canvas every screen shows. A screen whose bar covers scrolled content passes its own color.
    tabBarColor: Color = background,
    backButtonIcon: ImageVector = ChevronLeft,
    showBackButton: Boolean = false,
    backButtonBackgroundColor: Color = navBar,
    backButtonColor: Color = foreground,
    onBackButtonPressed: () -> Unit = {},
    actions: (@Composable RowScope.() -> Unit)? = null,
    maxContentWidth: Dp = Dimens.pageMaxWidth,
    barHeight: Dp = if (showBackButton) Dimens.backTopBarHeight else Dimens.topBarHeight,
    circleButtons: Boolean = false,
) {
    val gutter = pageGutter()
    // The color spans the whole width; the back button, title, and actions line up with the page column below, which
    // has the same [maxContentWidth].
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(barHeight)
                .background(tabBarColor)
                .pageWidth(gutter, maxContentWidth)
                .padding(
                    start = if (circleButtons) gutter - CircleTouchInset else gutter,
                    end =
                        when {
                            circleButtons -> gutter - CircleTouchInset
                            actions == null -> gutter
                            else -> gutter - topBarActionInset
                        },
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBackButton) {
            // A light icon signals a dark backdrop, including over artwork when the rest of the app uses Light.
            val ripple =
                if (backButtonColor.luminance() >= LIGHT_ICON_LUMINANCE) {
                    BackOnDarkRipple
                } else {
                    LocalRippleConfiguration.current
                }
            CompositionLocalProvider(LocalRippleConfiguration provides ripple) {
                IconButton(
                    modifier =
                        if (circleButtons) {
                            Modifier
                        } else {
                            Modifier.size(Dimens.touchMin).clip(CircleShape).background(backButtonBackgroundColor)
                        },
                    onClick = onBackButtonPressed,
                ) {
                    // Over art the circle is 44 dp inside the button's 48 dp touch target.
                    Box(
                        modifier =
                            if (circleButtons) {
                                Modifier.size(Dimens.touchMin).clip(CircleShape).background(backButtonBackgroundColor)
                            } else {
                                Modifier
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            modifier = Modifier.size(BackIconSize),
                            imageVector = backButtonIcon,
                            tint = backButtonColor,
                            contentDescription = stringResource(Res.string.back_button_content_description),
                        )
                    }
                }
            }
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(
                        start = if (showBackButton) Dimens.space4 else 0.dp,
                        end = if (actions == null) titleEndPaddingWithoutActions else Dimens.space2,
                    ),
        ) {
            if (title.isNotEmpty()) {
                Text(
                    modifier = Modifier.semantics { heading() },
                    text = title,
                    style = titleStyle,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.caption,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        actions?.invoke(this)
    }
}

/**
 * The bar of a top-level screen: its [title], the screen's own [actions], and the profile button, which calls
 * [onProfileClick]. [barHeight] is the bar's height. Nested screens use [TopAppBar] with a back button instead.
 */
@Composable
fun TopLevelTopAppBar(
    title: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    barHeight: Dp = Dimens.topBarHeight,
) {
    TopAppBar(
        modifier = modifier,
        title = title,
        titleStyle = MaterialTheme.typography.h2,
        tabBarColor = Color.Transparent,
        barHeight = barHeight,
        actions = {
            actions()
            ProfileButton(onClick = onProfileClick)
        },
    )
}

private const val HERO_BUTTON_ALPHA = 0.85f
private val HeroButtonBackground = heroControl.copy(alpha = HERO_BUTTON_ALPHA)

// How full the bar is when the status bar icons stop showing over the art and take the bar's colors.
private const val BAR_FILLED_FOR_ICONS = 0.5f

/**
 * The back and share controls over Ink artwork, with a title that appears as the page scrolls under the bar. The art
 * reaches under the status bar, whose icons stay light until the bar has filled. With [circleButtons] the circles are
 * 44 dp, inset by the page gutter, and keep a 48 dp touch target, as the game page draws them.
 */
@Suppress("LongParameterList")
@Composable
internal fun HeroTopAppBar(
    title: String,
    shareTarget: ShareTarget?,
    onBack: () -> Unit,
    scrolledPx: () -> Int,
    subtitle: String = "",
    titleStyle: TextStyle = MaterialTheme.typography.body2,
    circleButtons: Boolean = false,
) {
    val fadeDistance = with(LocalDensity.current) { Dimens.backTopBarHeightWithInsets.toPx() }
    val fraction by remember(scrolledPx, fadeDistance) {
        derivedStateOf { (scrolledPx() / fadeDistance).coerceIn(0f, 1f) }
    }
    val overArt by remember { derivedStateOf { fraction < BAR_FILLED_FOR_ICONS } }
    LightStatusBarIcons(overDarkArt = overArt)
    val barColor = navBar.copy(alpha = fraction)
    val buttonColor = HeroButtonBackground.copy(alpha = HERO_BUTTON_ALPHA * (1f - fraction))
    val iconColor = lerp(heroText, foreground, fraction)
    Column {
        StatusBarOverlay(backgroundColor = barColor)
        TopAppBar(
            tabBarColor = barColor,
            title = title,
            titleStyle = titleStyle,
            titleColor = foreground.copy(alpha = fraction),
            subtitle = subtitle,
            showBackButton = true,
            backButtonBackgroundColor = buttonColor,
            backButtonColor = iconColor,
            onBackButtonPressed = onBack,
            circleButtons = circleButtons,
            actions =
                if (shareTarget != null) {
                    {
                        ShareButton(
                            target = shareTarget,
                            backgroundColor = buttonColor,
                            iconColor = iconColor,
                            circle = circleButtons,
                        )
                    }
                } else {
                    null
                },
        )
    }
}

/** The account button opens Profile with [onClick]. */
@Composable
fun ProfileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier =
            modifier.pointerHoverIcon(PointerIcon.Hand),
    ) {
        UserAvatar(contentDescription = stringResource(Res.string.profile_settings))
    }
}

/**
 * A secondary screen's loading or error state under a top bar with the back button alone, so a slow or failed load
 * never leaves the user without a way back. The state fills the rest of the screen through the modifier it gets.
 */
@Composable
fun BackOnlyFrame(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onHero: Boolean = false,
    content: @Composable (modifier: Modifier) -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        SpacerStatusBarInsets()
        TopAppBar(
            showBackButton = true,
            onBackButtonPressed = onBack,
            backButtonBackgroundColor = if (onHero) HeroButtonBackground else navBar,
            backButtonColor = if (onHero) heroText else foreground,
        )
        content(Modifier.weight(1f))
    }
}

@Preview
@Composable
internal fun TopAppBarPreview() {
    BraindanceTheme {
        TopAppBar(
            title = "Title",
            subtitle = "Subtitle",
            showBackButton = true,
            onBackButtonPressed = {},
        )
    }
}

@Preview
@Composable
internal fun TopLevelTopAppBarPreview() {
    BraindanceTheme {
        TopLevelTopAppBar(title = "Library", onProfileClick = {})
    }
}

@Preview
@Composable
internal fun ProfileButtonPreview() {
    BraindanceTheme {
        ProfileButton(onClick = {})
    }
}

@Preview
@Composable
internal fun BackOnlyFramePreview() {
    BraindanceTheme {
        BackOnlyFrame(onBack = {}) { modifier ->
            Text(text = "Something went wrong", modifier = modifier.padding(Dimens.space4))
        }
    }
}

@Preview
@Composable
internal fun HeroTopAppBarPreview() {
    BraindanceTheme {
        Column(Modifier.background(heroControl)) {
            HeroTopAppBar(
                title = "A sample giveaway",
                shareTarget = ShareTarget.Giveaway(id = 1, name = "A sample giveaway"),
                onBack = {},
                scrolledPx = { 0 },
            )
        }
    }
}
