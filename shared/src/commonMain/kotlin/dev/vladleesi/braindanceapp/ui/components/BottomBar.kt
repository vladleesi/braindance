// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.SnackbarHostState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routeLink
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.navigation.routes.registerNestedRoute
import dev.vladleesi.braindanceapp.navigation.routes.registerTopLevelRoute
import dev.vladleesi.braindanceapp.navigation.toEntries
import dev.vladleesi.braindanceapp.system.DesktopLayout
import dev.vladleesi.braindanceapp.system.LocalThemeChoice
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.system.layoutPreferences
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.desktop.DesktopSidebar
import dev.vladleesi.braindanceapp.ui.components.desktop.DesktopSidebarCollapsedWidth
import dev.vladleesi.braindanceapp.ui.components.desktop.DesktopSidebarWidth
import dev.vladleesi.braindanceapp.ui.components.desktop.NavigationHeader
import dev.vladleesi.braindanceapp.ui.components.search.LocalSearchQuery
import dev.vladleesi.braindanceapp.ui.components.search.SearchQueryState
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.brandTrail
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import org.jetbrains.compose.resources.stringResource

private val NavStripeWidth = 7.dp
private val NavStripeHeight = 3.dp
private val BottomBarStripeWidth = 6.dp

private val BottomBarMarkGap = 3.dp
private val NavStripeGap = Dimens.micro

@Composable
internal fun NavigationScaffold(
    modifier: Modifier = Modifier,
    content: @Composable (modifier: Modifier) -> Unit,
) {
    val useRail = isLargeWindow()
    // Only the Web host enables the desktop layout, and with it the sidebar. Elsewhere this is null.
    val desktop = desktopLayout()
    val useSidebar = desktop != null
    val sidebar = remember { SidebarState(collapsedByChoice = layoutPreferences?.isSidebarCollapsed ?: true) }
    val sidebarWidth = animatedSidebarWidth(sidebar, desktop)
    val navigator = LocalNavigator.current
    // The scaffold and items share the width-only policy; defaults also consider height and posture.
    val navigationSuiteType =
        when {
            useSidebar -> NavigationSuiteType.None
            useRail -> NavigationSuiteType.WideNavigationRailCollapsed
            else -> NavigationSuiteType.ShortNavigationBarCompact
        }
    val items: @Composable () -> Unit = { NavigationItems(navigator = navigator, type = navigationSuiteType) }
    // Discover's search, shared with the desktop header's field and kept across recreation.
    val search = rememberSaveable(saver = SearchQueryState.Saver) { SearchQueryState() }
    val snackbar = remember { SnackbarHostState() }
    CompositionLocalProvider(LocalSearchQuery provides search, LocalComingSoonSnackbar provides snackbar) {
        NavigationSuiteScaffold(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(background)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            navigationSuiteType = navigationSuiteType,
            navigationSuiteColors =
                NavigationSuiteDefaults.colors(
                    shortNavigationBarContainerColor = navBar,
                    shortNavigationBarContentColor = foreground,
                    wideNavigationRailColors =
                        WideNavigationRailDefaults.colors(containerColor = navBar, contentColor = foreground),
                ),
            // The modifier's canvas background already fills this area, including the display-cutout padding, and is
            // the one background every screen shows. A second opaque fill, here or in a screen, would only repaint
            // every screen pixel once more each frame. The bar, rail, sidebar, and desktop header paint the darker
            // chrome color themselves.
            containerColor = Color.Transparent,
            contentColor = foreground,
            navigationItems = {
                if (useRail) {
                    // Keep every destination reachable in short landscape windows and with enlarged text. The
                    // scroll container clips to its content, so the bottom padding keeps the last item's selected
                    // line inside it.
                    Column(
                        modifier =
                            Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = NavStripeGap + NavStripeHeight),
                        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                    ) {
                        items()
                    }
                } else {
                    items()
                }
            },
        ) {
            // Composed before the content so keyboard focus reaches the navigation first, and drawn above it so sliding
            // screen transitions pass under it. The conditional is its own group, so resizing across the sidebar width
            // keeps the navigation display and each screen's state.
            if (useSidebar) {
                NavigationSidebar(
                    navigator = navigator,
                    collapsed = sidebar.isCollapsed(desktop),
                    onToggleCollapsed = if (desktop.hasSidebar) sidebar::toggle else null,
                    width = sidebarWidth,
                    modifier = Modifier.zIndex(1f),
                )
            }
            NavigationContent(
                navigator = navigator,
                sidebarWidth = sidebarWidth,
                search = search,
                content = content,
            )
            // The scaffold measures the content above the bottom bar and consumes its insets.
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(start = if (useSidebar) sidebarWidth else 0.dp)
                    .windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom),
                    ).padding(Dimens.space4),
            ) {
                ComingSoonToastHost(state = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/**
 * The screens, under the header in the desktop layout. The screens stay in the same place in the composition whether
 * the header shows or not, so resizing across the desktop layout's width keeps each screen's state. [search] is the
 * one Discover and the header's field share.
 */
@Composable
private fun NavigationContent(
    navigator: Navigator,
    sidebarWidth: Dp,
    search: SearchQueryState,
    content: @Composable (modifier: Modifier) -> Unit,
) {
    // System bars and cutouts only, not the keyboard: the keyboard covers the navigation bar, and a screen with
    // a text field makes room for it in its own scrolling content. Padding every screen by the keyboard would
    // count the navigation bar twice and squeeze screens to their title.
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                ).padding(start = sidebarWidth),
    ) {
        if (desktopLayout() != null) {
            NavigationHeader(navigator = navigator, search = search)
        }
        content(Modifier.fillMaxWidth().weight(1f))
    }
}

/** The top-level destinations in the bottom bar or the rail, as [type] shows them. */
@Composable
private fun NavigationItems(
    navigator: Navigator,
    type: NavigationSuiteType,
) {
    val itemColors =
        ShortNavigationBarItemDefaults.colors(
            selectedIconColor = foreground,
            selectedTextColorTopIconPosition = foreground,
            selectedTextColorStartIconPosition = foreground,
            selectedIndicatorColor = Color.Transparent,
            unselectedIconColor = secondaryText,
            unselectedTextColor = secondaryText,
        )
    val selectedRoute = navigator.state.topLevelRoute
    BottomBarRoute.routes.forEach { route ->
        val selected = route == selectedRoute
        NavigationSuiteItem(
            navigationSuiteType = type,
            icon = { Icon(imageVector = route.imageVector, contentDescription = null) },
            label = {
                Text(
                    text = stringResource(route.label),
                    style =
                        productType.caption.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    color = LocalContentColor.current,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        if (selected) {
                            Modifier.selectedLine(
                                stripe = BottomBarStripeWidth,
                                gap = BottomBarMarkGap,
                            )
                        } else {
                            Modifier
                        },
                )
            },
            selected = selected,
            colors = itemColors,
            onClick = { navigator.selectTab(route) },
            modifier = Modifier.routeLink(route),
        )
    }
}

/**
 * Whether the desktop sidebar is collapsed: by choice, which is remembered across visits on the Web, or because the
 * expanded sidebar does not fit the desktop layout.
 */
@Stable
private class SidebarState(
    collapsedByChoice: Boolean,
) {
    var collapsedByChoice by mutableStateOf(collapsedByChoice)
        private set

    fun isCollapsed(layout: DesktopLayout?): Boolean = collapsedByChoice || layout?.hasSidebar != true

    fun toggle() {
        collapsedByChoice = !collapsedByChoice
        layoutPreferences?.isSidebarCollapsed = collapsedByChoice
    }
}

// Material's emphasized easing over a short duration, for a change people asked for and watch.
private const val SIDEBAR_ANIMATION_MILLIS = Dimens.MOTION_MILLIS

/**
 * How far the sidebar insets the content: none outside the desktop layout. Collapsing and expanding it by choice
 * animates the width, unless the system asks for less motion. Resizing the window across the desktop layout's sizes
 * changes it at once, so the page follows the window's edge.
 */
@Composable
private fun animatedSidebarWidth(
    sidebar: SidebarState,
    layout: DesktopLayout?,
): Dp {
    val expanded by animateFloatAsState(
        targetValue = if (sidebar.collapsedByChoice) 0f else 1f,
        animationSpec =
            if (prefersReducedMotion()) snap() else tween(SIDEBAR_ANIMATION_MILLIS, easing = FastOutSlowInEasing),
        label = "Sidebar width",
    )
    return when {
        layout == null -> 0.dp
        !layout.hasSidebar -> DesktopSidebarCollapsedWidth
        else -> lerp(DesktopSidebarCollapsedWidth, DesktopSidebarWidth, expanded)
    }
}

/**
 * The desktop sidebar for the current navigation state, [width] wide. [collapsed] and [onToggleCollapsed] work as in
 * [DesktopSidebar].
 */
@Composable
private fun NavigationSidebar(
    navigator: Navigator,
    collapsed: Boolean,
    onToggleCollapsed: (() -> Unit)?,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val theme = LocalThemeChoice.current
    DesktopSidebar(
        selectedRoute = navigator.state.topLevelRoute,
        onRouteClick = { route -> navigator.selectTab(route) },
        themeMode = theme.mode,
        onChooseTheme = theme::choose,
        links = rememberProjectLinks(),
        modifier = modifier,
        collapsed = collapsed,
        onToggleCollapsed = onToggleCollapsed,
        width = width,
    )
}

/**
 * The three stripes under a collapsed or mobile navigation label, [gap] below it. The collapsed sidebar's stripes are
 * 7 dp wide ([NavStripeWidth]); the bottom bar's are 6 dp.
 */
internal fun Modifier.selectedLine(
    stripe: Dp = NavStripeWidth,
    gap: Dp = NavStripeGap,
): Modifier =
    drawWithContent {
        drawContent()
        drawNavMarker(Offset(center.x - navMarkerWidth(stripe).toPx() / 2, size.height + gap.toPx()), stripe)
    }

/** The stripes drawn into a box of [navMarkerWidth] by [NavMarkerHeight]. */
internal fun Modifier.navMarker(stripe: Dp = NavStripeWidth): Modifier =
    drawBehind { drawNavMarker(Offset.Zero, stripe) }

internal fun navMarkerWidth(stripe: Dp = NavStripeWidth): Dp =
    stripe * brandTrail.size + NavStripeGap * (brandTrail.size - 1)

internal val NavMarkerHeight = NavStripeHeight

private fun DrawScope.drawNavMarker(
    origin: Offset,
    stripe: Dp,
) {
    brandTrail.forEachIndexed { index, color ->
        drawRect(
            color = color,
            topLeft = origin + Offset(index * (stripe + NavStripeGap).toPx(), 0f),
            size = Size(stripe.toPx(), NavStripeHeight.toPx()),
        )
    }
}

@Composable
fun NavigationGraph(modifier: Modifier) {
    val navigator = LocalNavigator.current
    NavDisplay(
        entries =
            navigator.state.toEntries(
                entryProvider =
                    entryProvider {
                        // Bottom bar
                        registerTopLevelRoute<BottomBarRoute.HomeRoute>()
                        registerTopLevelRoute<BottomBarRoute.DiscoverRoute>()
                        registerTopLevelRoute<BottomBarRoute.ReleasesRoute>()
                        registerTopLevelRoute<BottomBarRoute.NewsRoute>()
                        registerTopLevelRoute<BottomBarRoute.LibraryRoute>()
                        // Nested routes
                        registerNestedRoute<ProfileRoute>()
                        registerNestedRoute<SignInRoute>()
                        registerNestedRoute<AccountRoute>()
                        registerNestedRoute<GameDetailsRoute>()
                        registerNestedRoute<GiveawayDetailsRoute>()
                        registerNestedRoute<EventsRoute>()
                        registerNestedRoute<CompilationRoute>()
                    },
            ),
        modifier = modifier,
        onBack = { navigator.goBack() },
    )
}
