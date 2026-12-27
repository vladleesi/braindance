// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.Route
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.registerNestedRoute
import dev.vladleesi.braindanceapp.navigation.routes.registerTopLevelRoute
import dev.vladleesi.braindanceapp.navigation.toEntries
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.ui.search.LocalSearchQuery
import dev.vladleesi.braindanceapp.ui.search.SearchQueryState
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.brandTrail
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import org.jetbrains.compose.resources.stringResource

private val NavStripeHeight = 3.dp
private val BottomBarStripeWidth = 6.dp

private val BottomBarMarkGap = 3.dp
private val NavStripeGap = Dimens.micro

/**
 * The app's frame: the canvas, the bottom bar or rail, and the screens. [messages] is what shows over every screen,
 * such as the dialog for changes lost when a session ended. [toasts] is what shows over the screens just above the
 * bottom bar, such as the Library's notices, stacked over the coming-soon message. The root passes both in, so the
 * scaffold needs no Koin.
 */
@Composable
internal fun NavigationScaffold(
    modifier: Modifier = Modifier,
    messages: @Composable () -> Unit = {},
    toasts: @Composable () -> Unit = {},
    content: @Composable (modifier: Modifier) -> Unit,
) {
    val useRail = isLargeWindow()
    val navigator = LocalNavigator.current
    // The scaffold and items share the width-only policy; defaults also consider height and posture.
    val navigationSuiteType =
        when {
            useRail -> NavigationSuiteType.WideNavigationRailCollapsed
            else -> NavigationSuiteType.ShortNavigationBarCompact
        }
    val items: @Composable () -> Unit = { NavigationItems(navigator = navigator, type = navigationSuiteType) }
    // Discover's search, kept across recreation.
    val search = rememberSaveable(saver = SearchQueryState.Saver) { SearchQueryState() }
    val snackbar = remember { SnackbarHostState() }
    val modalCover = remember { ModalCover() }
    CompositionLocalProvider(
        LocalSearchQuery provides search,
        LocalComingSoonSnackbar provides snackbar,
        LocalModalCover provides modalCover,
    ) {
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
            // every screen pixel once more each frame. The bar and rail paint the darker chrome color themselves.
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
            NavigationContent(content = content)
            // The scaffold measures the content above the bottom bar and consumes its insets.
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom),
                    ).padding(Dimens.space4),
            ) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                ) {
                    toasts()
                    ComingSoonToastHost(state = snackbar)
                }
            }
        }
        // Over every screen, from the app's root: the scaffold knows nothing of Koin, so a test can compose it alone.
        messages()
    }
}

/** The screens. */
@Composable
private fun NavigationContent(content: @Composable (modifier: Modifier) -> Unit) {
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
                ),
    ) {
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
        )
    }
}

/** The three stripes, each [stripe] wide, under the selected navigation label, [gap] below it. */
private fun Modifier.selectedLine(
    stripe: Dp,
    gap: Dp,
): Modifier =
    drawWithContent {
        drawContent()
        drawNavMarker(Offset(center.x - navMarkerWidth(stripe).toPx() / 2, size.height + gap.toPx()), stripe)
    }

private fun navMarkerWidth(stripe: Dp): Dp = stripe * brandTrail.size + NavStripeGap * (brandTrail.size - 1)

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

/** Every screen the app can show, so a route that is saved and restored always finds its screen. */
internal fun EntryProviderScope<in Route>.registerRoutes() {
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
    registerNestedRoute<SettingsProfileRoute>()
    registerNestedRoute<GameDetailsRoute>()
    registerNestedRoute<GiveawayDetailsRoute>()
    registerNestedRoute<EventsRoute>()
    registerNestedRoute<CompilationRoute>()
    registerNestedRoute<LibraryListRoute>()
    registerNestedRoute<UserRoute>()
}

@Composable
fun NavigationGraph(modifier: Modifier) {
    val navigator = LocalNavigator.current
    NavDisplay(
        entries = navigator.state.toEntries(entryProvider = entryProvider { registerRoutes() }),
        modifier = modifier,
        onBack = { navigator.goBack() },
    )
}
