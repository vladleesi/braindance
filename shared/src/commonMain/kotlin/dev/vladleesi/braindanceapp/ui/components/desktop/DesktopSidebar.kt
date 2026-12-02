// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.desktop

import Check
import PanelLeftClose
import PanelLeftOpen
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routeLink
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.app_name
import dev.vladleesi.braindanceapp.resources.mark_echo_on_ink
import dev.vladleesi.braindanceapp.resources.sidebar_collapse
import dev.vladleesi.braindanceapp.resources.sidebar_expand
import dev.vladleesi.braindanceapp.resources.sidebar_help
import dev.vladleesi.braindanceapp.resources.sidebar_theme_menu
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.BrandWordmark
import dev.vladleesi.braindanceapp.ui.components.FullWindowOverlay
import dev.vladleesi.braindanceapp.ui.components.NavMarkerHeight
import dev.vladleesi.braindanceapp.ui.components.PreviewProjectLinks
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.THEME_SELECTION_MILLIS
import dev.vladleesi.braindanceapp.ui.components.ThemeSelector
import dev.vladleesi.braindanceapp.ui.components.icon
import dev.vladleesi.braindanceapp.ui.components.label
import dev.vladleesi.braindanceapp.ui.components.navMarker
import dev.vladleesi.braindanceapp.ui.components.navMarkerWidth
import dev.vladleesi.braindanceapp.ui.components.selectedLine
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.chromeLine
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.SidebarHelp
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondary
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.ui.style.secondaryVariant
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The width of the expanded [DesktopSidebar]. The navigation scaffold insets its content by it. */
val DesktopSidebarWidth = Dimens.sidebarExpandedWidth

/** The width of the collapsed [DesktopSidebar]: Material's navigation rail width. */
val DesktopSidebarCollapsedWidth = Dimens.sidebarCollapsedWidth

private val ItemMinHeight = Dimens.touchMin

// The collapse button keeps one place in both states: centered in the collapsed rail, which the expanded sidebar
// leaves it in.
private val ToggleStartInset = (DesktopSidebarCollapsedWidth - ItemMinHeight) / 2 - Dimens.space4

private val ItemIconSize = 20.dp

// The expanded sidebar's stripes are 6 dp wide, the collapsed rail's 7 dp.
private val ExpandedStripeWidth = 6.dp

// The theme menu holds three short choices, so it is far narrower and its rows lower than the help menu's.
private val ThemePopupWidth = 144.dp
private val ThemeRowHeight = 36.dp

// A collapsed item's icon sits in a pill like the navigation rail's on tablets.
private val CollapsedIndicatorWidth = 56.dp
private val CollapsedIndicatorHeight = 32.dp

// 26 dp tall is 160 dp wide: above the wordmark's 120 dp minimum, and it fits the sidebar's content width.
private val BrandHeight = 26.dp

// The kit's `mark-echo-on-ink.png`: its Ink tile holds the mark, so it reads the same on the dark and light chrome.
private val MarkSize = 40.dp

// How long the two layouts take to cross-fade while the scaffold animates the sidebar's width.
private const val LAYOUT_FADE_MILLIS = Dimens.MOTION_MILLIS

// The theme and help buttons, which the rail stacks above its toggle.
private const val UTILITY_BUTTON_COUNT = 2

/**
 * The desktop navigation sidebar: the brand, the top-level destinations, and at the bottom a help button that opens
 * the [links] a site's footer would hold (legal pages, support, and the data credits). Profile is the header's account
 * button. [selectedRoute] is the destination that owns the current back stack. [onRouteClick] selects a destination.
 *
 * [collapsed] narrows it to a rail of icons with short labels under the small mark. [onToggleCollapsed], when given,
 * shows the button that switches between the two in either footer. Narrow windows can use a fixed rail.
 * [width] is the sidebar's current width, which the scaffold animates between the two. The layouts cross-fade inside
 * it, each at its own width, so nothing reflows while it moves. The brand row is as tall as the desktop header, so the
 * logo and the search field share a line.
 */
@Suppress("LongParameterList")
@Composable
fun DesktopSidebar(
    selectedRoute: NavKey,
    onRouteClick: (BottomBarRoute) -> Unit,
    themeMode: ThemeMode,
    onChooseTheme: (ThemeMode) -> Unit,
    links: ProjectLinks,
    modifier: Modifier = Modifier,
    collapsed: Boolean = false,
    onToggleCollapsed: (() -> Unit)? = null,
    width: Dp = if (collapsed) DesktopSidebarCollapsedWidth else DesktopSidebarWidth,
) {
    val destinations: @Composable (collapsed: Boolean) -> Unit = { compact ->
        BottomBarRoute.routes.forEach { route ->
            val selected = route == selectedRoute
            val icon: @Composable (Color) -> Unit = { contentColor ->
                Icon(
                    imageVector = route.imageVector,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(ItemIconSize),
                )
            }
            val label = stringResource(route.label)
            val itemModifier = Modifier.routeLink(route)
            if (compact) {
                CollapsedSidebarItem(label, selected, { onRouteClick(route) }, itemModifier, icon)
            } else {
                SidebarItem(label, selected, { onRouteClick(route) }, itemModifier, icon)
            }
        }
    }
    val edge = chromeLine
    Box(
        modifier =
            modifier
                .width(width)
                .fillMaxHeight()
                .background(navBar)
                .drawBehind {
                    val stroke = Dimens.one.toPx()
                    val x = if (layoutDirection == LayoutDirection.Ltr) size.width - stroke / 2 else stroke / 2
                    drawLine(edge, Offset(x, 0f), Offset(x, size.height), stroke)
                }.clipToBounds(),
    ) {
        Crossfade(
            targetState = collapsed,
            animationSpec = if (prefersReducedMotion()) snap() else tween(LAYOUT_FADE_MILLIS),
            label = "Sidebar layout",
        ) { rail ->
            val rows = controlRows(rail = rail, hasToggle = onToggleCollapsed != null)
            val controlsSpace =
                Dimens.one + Dimens.space2 + ItemMinHeight * rows + Dimens.space1 * (rows - 1) + Dimens.space4
            Column(
                modifier =
                    Modifier
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(if (rail) DesktopSidebarCollapsedWidth else DesktopSidebarWidth)
                        .fillMaxHeight()
                        .padding(start = edgePadding(rail), end = edgePadding(rail), bottom = controlsSpace),
                horizontalAlignment = if (rail) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                SidebarBrand(collapsed = rail)
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = Dimens.space2),
                    verticalArrangement = Arrangement.spacedBy(if (rail) Dimens.space2 else Dimens.space1),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    destinations(rail)
                }
            }
        }
        // The toggle keeps the same layout slot and keyboard focus while the destinations cross-fade.
        SidebarControls(
            collapsed = collapsed,
            width = width,
            onToggle = onToggleCollapsed,
            themeMode = themeMode,
            onChooseTheme = onChooseTheme,
            links = links,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

/**
 * How many rows of [ItemMinHeight] the bottom controls take: one in the expanded sidebar, or the theme and help buttons
 * stacked above the toggle, when there is one, in the rail.
 */
private fun controlRows(
    rail: Boolean,
    hasToggle: Boolean,
): Int = if (rail) UTILITY_BUTTON_COUNT + (if (hasToggle) 1 else 0) else 1

/** The collapse button keeps its focus while the destination layouts cross-fade. */
@Suppress("LongParameterList")
@Composable
private fun SidebarControls(
    collapsed: Boolean,
    width: Dp,
    onToggle: (() -> Unit)?,
    themeMode: ThemeMode,
    onChooseTheme: (ThemeMode) -> Unit,
    links: ProjectLinks,
    modifier: Modifier = Modifier,
) {
    var helpOpen by remember { mutableStateOf(false) }
    val helpFocus = remember { FocusRequester() }
    val expanded = !collapsed && width >= DesktopSidebarWidth
    val stacked = collapsed && width <= DesktopSidebarCollapsedWidth
    Box(modifier.fillMaxWidth().padding(horizontal = Dimens.space4, vertical = Dimens.space4)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(Dimens.one).background(divider))
            Spacer(Modifier.height(Dimens.space2))
            val help: @Composable () -> Unit = {
                SidebarUtilityButton(
                    icon = SidebarHelp,
                    label = stringResource(Res.string.sidebar_help),
                    onClick = { helpOpen = true },
                    modifier = Modifier.focusRequester(helpFocus),
                )
            }
            if (stacked) {
                val start = (width - ItemMinHeight) / 2
                val rows = controlRows(rail = true, hasToggle = onToggle != null)
                val bottom = Dimens.space4 + (ItemMinHeight + Dimens.space1) * rows
                SidebarThemeMenu(themeMode, onChooseTheme, start = start, bottom = bottom)
                Spacer(Modifier.height(Dimens.space1))
                help()
                if (onToggle != null) Spacer(Modifier.height(ItemMinHeight + Dimens.space1))
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(ItemMinHeight),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.size(ItemMinHeight))
                    if (expanded) {
                        ThemeSelector(themeMode, onChooseTheme)
                        help()
                    }
                }
            }
        }
        if (onToggle != null) {
            SidebarUtilityButton(
                icon = if (collapsed) PanelLeftOpen else PanelLeftClose,
                label = stringResource(if (collapsed) Res.string.sidebar_expand else Res.string.sidebar_collapse),
                onClick = onToggle,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = ToggleStartInset),
            )
        }
    }
    if (helpOpen && (stacked || expanded)) {
        val start = if (expanded) width - Dimens.space4 - ItemMinHeight else (width - ItemMinHeight) / 2
        val toggleSpace = if (stacked && onToggle != null) ItemMinHeight + Dimens.space1 else 0.dp
        val bottom = Dimens.space4 + ItemMinHeight + toggleSpace + Dimens.space2
        val focusManager = LocalFocusManager.current
        val inputMode = LocalInputModeManager.current
        FullWindowOverlay {
            SidebarHelpPopup(links = links, start = start, bottom = bottom) {
                focusManager.clearFocus(force = true)
                helpOpen = false
                if (inputMode.inputMode == InputMode.Keyboard) helpFocus.requestFocus()
            }
        }
    }
}

@Composable
private fun SidebarThemeMenu(
    mode: ThemeMode,
    onChoose: (ThemeMode) -> Unit,
    start: Dp,
    bottom: Dp,
) {
    var open by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inputMode = LocalInputModeManager.current
    val label = stringResource(Res.string.sidebar_theme_menu, stringResource(mode.label))
    val close = {
        focusManager.clearFocus(force = true)
        open = false
        if (inputMode.inputMode == InputMode.Keyboard) focus.requestFocus()
    }
    Box(
        modifier =
            Modifier
                .size(ItemMinHeight)
                .background(if (MaterialTheme.colors.isLight) secondary else surface, CornerShapes.large)
                .border(Dimens.one, secondaryVariant, CornerShapes.large)
                .focusRequester(focus)
                .semantics { contentDescription = label }
                .sidebarControl { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = mode,
            animationSpec = if (prefersReducedMotion()) snap() else tween(THEME_SELECTION_MILLIS),
            label = "Theme icon",
        ) { choice ->
            Icon(choice.icon, contentDescription = null, tint = foreground, modifier = Modifier.size(ItemIconSize))
        }
    }
    if (open) {
        FullWindowOverlay {
            SidebarPopup(start = start, bottom = bottom, onClose = close, width = ThemePopupWidth) {
                SidebarThemeOptions(mode, label, onChoose, close)
            }
        }
    }
}

@Composable
private fun SidebarThemeOptions(
    mode: ThemeMode,
    label: String,
    onChoose: (ThemeMode) -> Unit,
    onClose: () -> Unit,
) {
    val selectedFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { selectedFocus.requestFocus() }
    Column(
        modifier =
            Modifier
                .sidebarMenuFocus(label, onClose)
                .padding(Dimens.space1)
                .verticalScroll(rememberScrollState()),
    ) {
        ThemeMode.entries.forEach { choice ->
            val focusModifier = if (choice == mode) Modifier.focusRequester(selectedFocus) else Modifier
            Row(
                modifier =
                    focusModifier
                        .fillMaxWidth()
                        .heightIn(min = ThemeRowHeight)
                        .semantics { selected = choice == mode }
                        .sidebarControl {
                            onChoose(choice)
                            onClose()
                        }.padding(horizontal = Dimens.space2, vertical = Dimens.space1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = choice.icon,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.space4),
                    tint = secondaryText,
                )
                Text(
                    text = stringResource(choice.label),
                    style = MaterialTheme.typography.subtitle1,
                    color = foreground,
                    modifier = Modifier.weight(1f).padding(horizontal = Dimens.space2),
                )
                if (choice == mode) {
                    Icon(Check, contentDescription = null, modifier = Modifier.size(Dimens.space3), tint = foreground)
                }
            }
        }
    }
}

@Composable
private fun SidebarUtilityButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(ItemMinHeight).sidebarControl(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = secondaryText, modifier = Modifier.size(ItemIconSize))
    }
}

/** A sidebar button's target, with the theme ripple, keyboard focus ring, and hand pointer. */
@Composable
internal fun Modifier.sidebarControl(onClick: () -> Unit): Modifier {
    val shape = CornerShapes.large
    val interactionSource = remember { MutableInteractionSource() }
    return clip(shape)
        .focusRing(interactionSource.isFocusVisible(), shape)
        .pointerHoverIcon(PointerIcon.Hand)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            role = Role.Button,
            onClick = onClick,
        )
}

/** The wordmark or small mark, in a row as tall as the desktop header. */
@Composable
private fun SidebarBrand(collapsed: Boolean) {
    Box(modifier = Modifier.height(DesktopHeaderHeight), contentAlignment = Alignment.CenterStart) {
        if (collapsed) {
            Image(
                painter = painterResource(Res.drawable.mark_echo_on_ink),
                contentDescription = stringResource(Res.string.app_name),
                modifier = Modifier.size(MarkSize).clip(CornerShapes.small),
            )
        } else {
            BrandWordmark(BrandHeight, Modifier.padding(start = Dimens.space3))
        }
    }
}

private fun edgePadding(collapsed: Boolean) = if (collapsed) Dimens.space2 else Dimens.space4

/**
 * One destination row. The selected row has a contrasting surface and a thin indicator. Hover and press use the
 * theme ripple, and keyboard focus draws an outline that a click does not leave behind.
 */
@Composable
private fun SidebarItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (contentColor: Color) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (selected) foreground else secondaryText
    val selectedFill = secondary
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ItemMinHeight)
                .clip(CornerShapes.row)
                .background(if (selected) selectedFill else Color.Transparent)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.row)
                .pointerHoverIcon(PointerIcon.Hand)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Tab,
                    onClick = onClick,
                ).padding(end = Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.padding(start = Dimens.space3).size(ItemIconSize)) { icon(contentColor) }
        Text(
            text = label,
            style = productType.label.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.space3).weight(1f),
        )
        if (selected) {
            Box(
                Modifier.size(navMarkerWidth(ExpandedStripeWidth), NavMarkerHeight).navMarker(ExpandedStripeWidth),
            )
        }
    }
}

/**
 * One destination in the collapsed sidebar, as the navigation rail shows it: the icon in a pill, which the selected
 * destination fills, over its short label with a line under it. The whole item is the target.
 */
@Composable
private fun CollapsedSidebarItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (contentColor: Color) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (selected) foreground else secondaryText
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(CornerShapes.small)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.small)
                .pointerHoverIcon(PointerIcon.Hand)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Tab,
                    onClick = onClick,
                ).padding(vertical = Dimens.space1),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.space1),
    ) {
        Box(
            modifier = Modifier.size(width = CollapsedIndicatorWidth, height = CollapsedIndicatorHeight),
            contentAlignment = Alignment.Center,
        ) {
            icon(contentColor)
        }
        Text(
            text = label,
            style = productType.caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (selected) Modifier.selectedLine() else Modifier,
        )
    }
}

@Preview
@Composable
internal fun DesktopSidebarPreview() {
    BraindanceTheme {
        DesktopSidebar(
            selectedRoute = BottomBarRoute.HomeRoute,
            onRouteClick = {},
            themeMode = ThemeMode.System,
            onChooseTheme = {},
            links = PreviewProjectLinks,
            onToggleCollapsed = {},
        )
    }
}

@Preview
@Composable
internal fun CollapsedDesktopSidebarPreview() {
    BraindanceTheme {
        DesktopSidebar(
            selectedRoute = BottomBarRoute.DiscoverRoute,
            onRouteClick = {},
            themeMode = ThemeMode.System,
            onChooseTheme = {},
            links = PreviewProjectLinks,
            collapsed = true,
            onToggleCollapsed = {},
        )
    }
}

@Preview
@Composable
internal fun SidebarControlsPreview() {
    BraindanceTheme {
        Box(Modifier.width(DesktopSidebarWidth).background(navBar)) {
            SidebarControls(
                collapsed = false,
                width = DesktopSidebarWidth,
                onToggle = {},
                themeMode = ThemeMode.System,
                onChooseTheme = {},
                links = PreviewProjectLinks,
            )
        }
    }
}

@Preview
@Composable
internal fun SidebarThemeMenuPreview() {
    BraindanceTheme(darkTheme = false) {
        SidebarThemeMenu(ThemeMode.System, {}, start = Dimens.space4, bottom = Dimens.space16)
    }
}

@Preview
@Composable
internal fun SidebarThemeOptionsPreview() {
    BraindanceTheme {
        SidebarPopup(start = Dimens.space4, bottom = Dimens.space16, onClose = {}) {
            SidebarThemeOptions(ThemeMode.System, "Theme", {}, {})
        }
    }
}

@Preview
@Composable
internal fun SidebarUtilityButtonPreview() {
    BraindanceTheme {
        Row(Modifier.background(surface)) {
            SidebarUtilityButton(icon = PanelLeftClose, label = "Collapse sidebar", onClick = {})
            SidebarUtilityButton(icon = SidebarHelp, label = "Help & links", onClick = {})
        }
    }
}
