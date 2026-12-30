// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import ChevronLeft
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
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
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.onMedia
import dev.vladleesi.braindanceapp.ui.style.productType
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
    backButtonBackgroundColor: Color = control,
    backButtonColor: Color = foreground,
    onBackButtonPressed: () -> Unit = {},
    actions: (@Composable RowScope.() -> Unit)? = null,
    maxContentWidth: Dp = Dimens.pageMaxWidth,
    barHeight: Dp = if (showBackButton) Dimens.backTopBarHeight else Dimens.topBarHeight,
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
                    // Every button here is a round one, at both ends.
                    start = if (showBackButton) gutter - CircleTouchInset else gutter,
                    end = if (actions != null) gutter - CircleTouchInset else gutter,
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
                IconButton(onClick = onBackButtonPressed) {
                    // The circle is 44 dp inside the button's 48 dp touch target.
                    Box(
                        modifier =
                            Modifier
                                .size(Dimens.touchMin)
                                .clip(CircleShape)
                                .background(backButtonBackgroundColor),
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
 * The head of a top-level screen: its [kicker] as the running head, with [kickerActions] beside it, then the [title]
 * with a [titleNote] such as the "Coming soon" tag, the screen's own [actions], and the profile button, which calls
 * [onProfileClick]. Nested screens use [TopAppBar] with a back button instead.
 */
@Suppress("LongParameterList")
@Composable
internal fun TopLevelTopAppBar(
    title: String,
    kicker: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    kickerActions: (@Composable RowScope.() -> Unit)? = null,
    titleNote: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val gutter = pageGutter()
    Column(modifier.pageWidth(gutter).padding(top = KickerTop)) {
        // Round buttons are taller than the words' row and reach past it, so the title keeps its place.
        Box(Modifier.height(KickerHeight).padding(horizontal = gutter), contentAlignment = Alignment.Center) {
            RunningHead(
                text = kicker,
                actions = kickerActions,
                modifier = Modifier.wrapContentHeight(unbounded = true),
            )
        }
        // The title and the buttons share the first line. A note that wraps under the title makes the bar taller and
        // moves neither, so the title stands in the same place on every tab.
        val titleStyle = productType.titleMobile
        val titleHeight = with(LocalDensity.current) { (titleStyle.fontSize * titleStyle.lineHeight.value).toDp() }
        val lineHeight = titleHeight.coerceAtLeast(TitleLineMinHeight)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.topBarHeight)
                    .padding(start = gutter, end = gutter - topBarActionInset)
                    .padding(vertical = TitleLineInset),
        ) {
            FlowRow(
                modifier = Modifier.weight(1f).padding(end = Dimens.space2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    maxLines = 1,
                    modifier = Modifier.heightIn(min = lineHeight).wrapContentHeight().semantics { heading() },
                )
                titleNote()
            }
            Row(modifier = Modifier.height(lineHeight), verticalAlignment = Alignment.CenterVertically) {
                actions()
                ProfileButton(onClick = onProfileClick)
            }
        }
    }
}

private val KickerTop = 16.dp
private val KickerHeight = 20.dp

// An icon button's touch target, which with the inset above and under it is the bar's 64 dp.
private val TitleLineMinHeight = 48.dp
private val TitleLineInset = (Dimens.topBarHeight - TitleLineMinHeight) / 2

private const val HERO_BUTTON_ALPHA = 0.85f
private val HeroButtonBackground = heroControl.copy(alpha = HERO_BUTTON_ALPHA)

// How full the bar is when the status bar icons stop showing over the art and take the bar's colors.
private const val BAR_FILLED_FOR_ICONS = 0.5f

/**
 * The back and share controls of a page with a picture hero, with a title that appears as the page scrolls under the
 * bar. The round buttons take the theme's control fill, or dark glass [overPicture], where the status bar's icons also
 * stay light until the bar has filled. The circles are 44 dp, inset by the page gutter, with a 48 dp touch target.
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
    overPicture: Boolean = false,
) {
    val fadeDistance = with(LocalDensity.current) { Dimens.backTopBarHeightWithInsets.toPx() }
    val fraction by remember(scrolledPx, fadeDistance) {
        derivedStateOf { (scrolledPx() / fadeDistance).coerceIn(0f, 1f) }
    }
    val overArt by remember { derivedStateOf { fraction < BAR_FILLED_FOR_ICONS } }
    LightStatusBarIcons(overDarkArt = overPicture && overArt)
    val barColor = navBar.copy(alpha = fraction)
    val buttonColor =
        if (overPicture) {
            HeroButtonBackground.copy(alpha = HERO_BUTTON_ALPHA * (1f - fraction))
        } else {
            control.copy(alpha = 1f - fraction)
        }
    val iconColor = if (overPicture) lerp(onMedia, foreground, fraction) else foreground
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
            actions =
                if (shareTarget != null) {
                    {
                        ShareButton(
                            target = shareTarget,
                            backgroundColor = buttonColor,
                            iconColor = iconColor,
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
    content: @Composable (modifier: Modifier) -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        SpacerStatusBarInsets()
        TopAppBar(
            showBackButton = true,
            onBackButtonPressed = onBack,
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
        TopLevelTopAppBar(title = "Library", kicker = "Your collection and lists", onProfileClick = {})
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
