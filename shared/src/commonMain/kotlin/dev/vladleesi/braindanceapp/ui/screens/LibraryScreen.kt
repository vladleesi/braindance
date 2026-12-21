// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import Plus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.label
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_card_to_be_announced
import dev.vladleesi.braindanceapp.resources.library_empty_lists
import dev.vladleesi.braindanceapp.resources.library_empty_status
import dev.vladleesi.braindanceapp.resources.library_empty_wishlist
import dev.vladleesi.braindanceapp.resources.library_loading
import dev.vladleesi.braindanceapp.resources.library_new_list
import dev.vladleesi.braindanceapp.resources.library_no_match
import dev.vladleesi.braindanceapp.resources.library_session_unreadable
import dev.vladleesi.braindanceapp.resources.navigation_library
import dev.vladleesi.braindanceapp.system.LibraryViewChoice
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.system.LocalLibraryViewChoice
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.TopLevelTopAppBar
import dev.vladleesi.braindanceapp.ui.components.bleedPast
import dev.vladleesi.braindanceapp.ui.components.library.BindPage
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPicker
import dev.vladleesi.braindanceapp.ui.components.library.LibraryBanner
import dev.vladleesi.braindanceapp.ui.components.library.LibraryBannerKind
import dev.vladleesi.braindanceapp.ui.components.library.LibraryChips
import dev.vladleesi.braindanceapp.ui.components.library.LibraryEverythingEmptyBlock
import dev.vladleesi.braindanceapp.ui.components.library.LibraryFailureBlock
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGameEntry
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGrid
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGuestBlock
import dev.vladleesi.braindanceapp.ui.components.library.LibraryListCard
import dev.vladleesi.braindanceapp.ui.components.library.LibraryListsFooter
import dev.vladleesi.braindanceapp.ui.components.library.LibraryMessageBlock
import dev.vladleesi.braindanceapp.ui.components.library.LibraryTab
import dev.vladleesi.braindanceapp.ui.components.library.LibraryTabs
import dev.vladleesi.braindanceapp.ui.components.library.LibraryToolbar
import dev.vladleesi.braindanceapp.ui.components.library.ListFormDialog
import dev.vladleesi.braindanceapp.ui.components.library.ListFormMode
import dev.vladleesi.braindanceapp.ui.components.library.PageModel
import dev.vladleesi.braindanceapp.ui.components.library.PickerListRef
import dev.vladleesi.braindanceapp.ui.components.library.PickerTarget
import dev.vladleesi.braindanceapp.ui.components.library.PullToRefresh
import dev.vladleesi.braindanceapp.ui.components.library.blockItem
import dev.vladleesi.braindanceapp.ui.components.library.fullSpanItem
import dev.vladleesi.braindanceapp.ui.components.library.isFirstLoad
import dev.vladleesi.braindanceapp.ui.components.library.label
import dev.vladleesi.braindanceapp.ui.components.library.libraryRetry
import dev.vladleesi.braindanceapp.ui.components.library.rememberBanner
import dev.vladleesi.braindanceapp.ui.components.library.rememberSectionInputs
import dev.vladleesi.braindanceapp.ui.components.library.sectionCounts
import dev.vladleesi.braindanceapp.ui.components.library.sortOptions
import dev.vladleesi.braindanceapp.ui.components.library.status
import dev.vladleesi.braindanceapp.ui.components.library.toolbarCount
import dev.vladleesi.braindanceapp.ui.components.library.toolbarItem
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryAccount
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryScreenState
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerPhase
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerState
import org.jetbrains.compose.resources.stringResource

private const val NO_DIALOG = 0
private const val NEW_LIST_DIALOG = 1
private val NewListTarget = 44.dp

@Composable
fun LibraryScreen(modifier: Modifier) {
    LibraryScreen(modifier = modifier, parts = koinLibraryParts())
}

/**
 * The Library tab: the Collection with a chip for each status, the Wishlist, and the lists, one grid that scrolls its
 * top bar away. Each part has its own view model, scroll, search and sort, and keeps them while another is shown and
 * across recreation. The end of a session clears all of them with the dialogs and the picker, so one account's search
 * or draft never shows for the next.
 */
@Composable
internal fun LibraryScreen(
    modifier: Modifier,
    parts: LibraryParts,
) {
    val account by parts.repository.account.collectAsStateWithLifecycle()
    // Another account is another screen: what one account typed, picked or drafted is never restored for the next,
    // also when the screen was away while the accounts changed (Account is pushed over this tab). Not knowing the
    // account, or nobody being signed in, is a screen of its own too, so nothing saved for an account shows there.
    key((account as? AuthState.SignedIn)?.userId) { LibraryScreenBody(modifier, parts) }
}

@Composable
@Suppress("LongMethod")
private fun LibraryScreenBody(
    modifier: Modifier,
    parts: LibraryParts,
) {
    val navigator = LocalNavigator.current
    val viewChoice = LocalLibraryViewChoice.current
    val holder = rememberSaveableStateHolder()
    var tabName by rememberSaveable { mutableStateOf(LibraryTab.Collection.name) }
    var chipName by rememberSaveable { mutableStateOf(LibrarySection.All.name) }
    var generation by rememberSaveable { mutableIntStateOf(0) }
    var dialog by rememberSaveable { mutableIntStateOf(NO_DIALOG) }
    var menuOpen by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<PickerTarget?>(null) }
    val tab = LibraryTab.valueOf(tabName)
    val section =
        when (tab) {
            LibraryTab.Collection -> LibrarySection.valueOf(chipName)
            LibraryTab.Wishlist -> LibrarySection.Wishlist
            LibraryTab.Lists -> LibrarySection.Lists
        }
    val pickerModel = parts.picker()
    val account by parts.repository.account.collectAsStateWithLifecycle()
    val signedOut = account == AuthState.SignedOut
    LaunchedEffect(signedOut) {
        if (!signedOut) return@LaunchedEffect
        dialog = NO_DIALOG
        menuOpen = false
        target = null
        LibrarySection.entries.forEach { holder.removeState(it.name) }
        generation += 1
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var leaveSearch by remember { mutableStateOf({}) }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = menuOpen || searchActive,
        onBackCompleted = {
            if (menuOpen) {
                menuOpen = false
            } else {
                keyboard?.hide()
                focusManager.clearFocus()
                leaveSearch()
            }
        },
    )
    key(generation) {
        holder.SaveableStateProvider(section.name) {
            val viewModel = parts.section(section)
            val state by viewModel.state.collectAsStateWithLifecycle()
            val syncStatus by parts.sync.status.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val onList = false
            val inputs =
                rememberSectionInputs(
                    if (section ==
                        LibrarySection.Wishlist
                    ) {
                        LibrarySort.Release
                    } else {
                        LibrarySort.Added
                    },
                )
            val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
            val focusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
            val firstCardVisible: () -> Boolean = {
                val firstId =
                    state.pager
                        ?.items
                        ?.firstOrNull()
                        ?.gameId
                firstId == null || gridState.layoutInfo.visibleItemsInfo.any { it.key == firstId }
            }
            BindPage(
                key = viewModel,
                model =
                    PageModel(
                        load = viewModel::load,
                        revalidate = viewModel::revalidate,
                        setSort = viewModel::setSort,
                        setSearch = viewModel::setSearch,
                    ),
                inputs = inputs,
                syncStatus = syncStatus,
                firstCardVisible = firstCardVisible,
            )
            leaveSearch = { inputs.search.clearText() }
            val searchHere = inputs.search.text.isNotEmpty()
            LaunchedEffect(searchHere) { if (!searchHere) searchActive = false }
            val retry = scope.libraryRetry(state.account, parts.sync, viewModel::retry, viewModel::refresh)
            val summary = state.summary
            val banner =
                rememberBanner(
                    status = syncStatus,
                    reloadFailed = state.pager?.reloadFailed == true,
                    hasData = summary != null,
                )
            val firstFailure =
                (summary == null && state.summaryFailed) ||
                    (state.pager?.phase is PagerPhase.Failed && state.pager?.items.isNullOrEmpty())
            val signedIn = state.account == LibraryAccount.SignedIn
            val loading =
                state.account == LibraryAccount.Unknown ||
                    (
                        signedIn &&
                            !firstFailure &&
                            (if (section == LibrarySection.Lists) summary == null else state.pager.isFirstLoad())
                    )
            val everythingEmpty =
                summary != null && summary.collectionTotal == 0 && summary.wishlistCount == 0 && summary.lists.isEmpty()
            val newListEnabled = summary != null && summary.lists.size < summary.caps.lists
            PullToRefresh(enabled = signedIn, onRefresh = {
                parts.sync.refreshNow()
                viewModel.refresh()
            }, modifier = modifier) {
                LibraryGrid(
                    pager = if (section == LibrarySection.Lists) null else state.pager,
                    skeleton = loading,
                    gridState = gridState,
                    mode = viewChoice.modeOn(section),
                    cardsHaveLabels = section.status() == null,
                    onLoadMore = viewModel::loadMore,
                    onRetryMore = viewModel::retry,
                    header = { sidePadding ->
                        libraryHeader(
                            sidePadding = sidePadding,
                            state = state,
                            tab = tab,
                            section = section,
                            banner = banner,
                            loading = loading,
                            firstFailure = firstFailure,
                            everythingEmpty = everythingEmpty,
                            newListEnabled = newListEnabled,
                            onNewList = { dialog = NEW_LIST_DIALOG },
                            onProfile = { navigator.navigate(ProfileRoute) },
                            onSelectTab = { tabName = it.name },
                            onSelectChip = { chipName = it.name },
                            onSignIn = { navigator.navigate(SignInRoute) },
                            onDiscover = { navigator.navigate(BottomBarRoute.DiscoverRoute) },
                            onRetry = retry,
                            onOpenList = { id -> navigator.navigate(LibraryListRoute(id)) },
                            toolbar = { modifier ->
                                LibraryToolbar(
                                    count = state.pager.toolbarCount(loading),
                                    search = inputs.search,
                                    sort = inputs.sort,
                                    options =
                                        sortOptions(
                                            wishlist = section == LibrarySection.Wishlist,
                                            onList = onList,
                                        ),
                                    onList = onList,
                                    onSort = { inputs.sort = it },
                                    view = viewChoice.mode,
                                    onView = viewChoice::choose,
                                    menuOpen = menuOpen,
                                    onMenuOpenChange = { menuOpen = it },
                                    onSubmitSearch = { keyboard?.hide() },
                                    onSearchFocusChanged = { searchActive = it || inputs.search.text.isNotEmpty() },
                                    modifier = modifier,
                                )
                            },
                        )
                    },
                    card = { item ->
                        val requester = focusRequesters.getOrPut(item.gameId) { FocusRequester() }
                        LibraryGameEntry(
                            mode = viewChoice.mode,
                            item = item,
                            cardLabel = item.libraryCardLabel(section),
                            showRelease = section == LibrarySection.Wishlist,
                            onList = false,
                            onOpen = { id -> navigator.open(GameDetailsRoute(id.toInt())) },
                            onQuickAction = { target = item.toPickerTarget(requester) },
                            quickActionFocus = requester,
                        )
                    },
                )
            }
        }
    }
    CollectionPicker(
        target = target,
        viewModel = pickerModel,
        repository = parts.repository,
        onClose = { target = null },
    )
    if (dialog == NEW_LIST_DIALOG && !signedOut) {
        val creator = parts.section(section)
        ListFormDialog(
            mode = ListFormMode.New,
            initialName = "",
            initialDescription = "",
            onSubmit = { name, description ->
                val made = creator.createList(name, description)
                if (made.problem == null) {
                    dialog = NO_DIALOG
                    made.id?.let { navigator.navigate(LibraryListRoute(it)) }
                }
                made.problem
            },
            onDismiss = { dialog = NO_DIALOG },
        )
    }
}

/** Whether a page was read and holds no game, the case a message stands in for. */
private fun PagerState<LibraryItem>?.hasNoGames(): Boolean =
    this != null && items.isEmpty() && phase == PagerPhase.Ready

/** The Lists overview has no games to show as rows, so it keeps the grid's spacing whatever the device chose. */
private fun LibraryViewChoice.modeOn(section: LibrarySection): LibraryViewMode =
    if (section == LibrarySection.Lists) LibraryViewMode.Grid else mode

/**
 * The card's picker target: where the game stood on the card, and the card's quick action to give focus back to.
 * On a list, [fromList] is that list, which the picker offers to take the game off first.
 */
internal fun LibraryItem.toPickerTarget(
    opener: FocusRequester,
    fromList: PickerListRef? = null,
): PickerTarget =
    PickerTarget(
        gameId = gameId,
        title = facts?.name,
        coverUrl = facts?.coverUrl.takeIf { facts?.adult != true },
        adult = facts?.adult == true,
        expected = standing,
        opener = opener,
        fromList = fromList,
    )

/** What a card says under its title in [section]: only what the section does not already say. */
@Composable
internal fun LibraryItem.libraryCardLabel(section: LibrarySection): String? {
    val status = (standing as? GameStanding.InCollection)?.status
    return when (section) {
        LibrarySection.All -> status?.label()
        LibrarySection.Wishlist -> {
            val date = facts?.release?.label() ?: stringResource(Res.string.library_card_to_be_announced)
            if (status != null) "$date · ${status.label()}" else date
        }
        LibrarySection.Lists -> null
        else -> status?.takeIf { it != section.status() }?.label()
    }
}

/** The grid's top: bar, tabs, chips, banner and toolbar, then the message or lists that stand in for cards. */
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
private fun LazyGridScope.libraryHeader(
    sidePadding: Dp,
    state: LibraryScreenState,
    tab: LibraryTab,
    section: LibrarySection,
    banner: LibraryBannerKind?,
    loading: Boolean,
    firstFailure: Boolean,
    everythingEmpty: Boolean,
    newListEnabled: Boolean,
    onNewList: () -> Unit,
    onProfile: () -> Unit,
    onSelectTab: (LibraryTab) -> Unit,
    onSelectChip: (LibrarySection) -> Unit,
    onSignIn: () -> Unit,
    onDiscover: () -> Unit,
    onRetry: () -> Unit,
    onOpenList: (String) -> Unit,
    toolbar: @Composable (Modifier) -> Unit,
) {
    val signedIn = state.account == LibraryAccount.SignedIn
    val summary = state.summary
    // One item with the status bar's room, so the grid's row gap does not open a second space above the bar.
    fullSpanItem("top-bar") {
        Column {
            SpacerStatusBarInsets()
            val title = stringResource(Res.string.navigation_library)
            TopLevelTopAppBar(
                title = title,
                onProfileClick = onProfile,
                modifier = Modifier.bleedPast(sidePadding),
                barHeight = Dimens.libraryTopBarHeight,
                actions = {
                    if (signedIn) NewListAction(enabled = newListEnabled, onClick = onNewList)
                },
            )
        }
    }
    when (state.account) {
        LibraryAccount.Unknown -> Unit
        LibraryAccount.Unreadable ->
            blockItem("unreadable") {
                LibraryFailureBlock(onRetry = onRetry, message = stringResource(Res.string.library_session_unreadable))
            }
        LibraryAccount.SignedOut ->
            blockItem("guest") {
                LibraryGuestBlock(
                    onSignIn = onSignIn,
                    onDiscover = onDiscover,
                )
            }
        LibraryAccount.SignedIn -> {
            fullSpanItem("tabs") {
                LibraryTabs(
                    selected = tab,
                    counts =
                        mapOf(
                            LibraryTab.Collection to summary?.collectionTotal,
                            LibraryTab.Wishlist to summary?.wishlistCount,
                            LibraryTab.Lists to summary?.lists?.size,
                        ),
                    onSelect = onSelectTab,
                )
            }
            // With nothing in the collection every chip would count zero, so only the tabs show. A chip that was chosen
            // before the last game left stays, so the player can go back to All.
            val collectionEmpty = summary != null && summary.collectionTotal == 0 && section == LibrarySection.All
            if (tab == LibraryTab.Collection && !collectionEmpty) {
                fullSpanItem("chips") {
                    LibraryChips(
                        selected = section,
                        counts = sectionCounts(summary?.collectionTotal, summary?.counts),
                        onSelect = onSelectChip,
                        parentInset = sidePadding,
                    )
                }
            }
            if (firstFailure) {
                blockItem("failure") { LibraryFailureBlock(onRetry = onRetry) }
                return
            }
            // The banner is known before the read, from the sync and the overview, so it is drawn while the page loads,
            // in the item it has after: nothing under it moves when the games arrive.
            banner?.let { kind -> fullSpanItem("banner") { LibraryBanner(kind) } }
            val pager = state.pager
            val showsEverythingEmpty = !loading && everythingEmpty && section == LibrarySection.All
            when {
                section == LibrarySection.Lists ->
                    if (loading) {
                        fullSpanItem("loading") {
                            val description = stringResource(Res.string.library_loading)
                            Box(Modifier.size(1.dp).semantics { contentDescription = description })
                        }
                    } else {
                        listsBody(summary, newListEnabled, onNewList, onOpenList)
                    }
                showsEverythingEmpty ->
                    blockItem("empty") {
                        LibraryEverythingEmptyBlock(
                            onDiscover = onDiscover,
                        )
                    }
                else -> {
                    // One call for the wait and for the games, so the toolbar is the same item through the change: a
                    // focused search field and an open menu stay. While it loads, a bar stands where the count goes.
                    toolbarItem(loading = loading) { toolbar(Modifier) }
                    val isEmpty = !loading && pager.hasNoGames()
                    if (isEmpty) {
                        blockItem("message") {
                            val query = pager?.query
                            val text =
                                when {
                                    query != null -> stringResource(Res.string.library_no_match, query)
                                    section == LibrarySection.Wishlist ->
                                        stringResource(
                                            Res.string.library_empty_wishlist,
                                        )
                                    else -> stringResource(Res.string.library_empty_status, section.label())
                                }
                            LibraryMessageBlock(body = text)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.listsBody(
    summary: LibrarySummary?,
    newListEnabled: Boolean,
    onNewList: () -> Unit,
    onOpenList: (String) -> Unit,
) {
    summary ?: return
    if (summary.lists.isEmpty()) {
        blockItem("no-lists") {
            LibraryMessageBlock(
                body = stringResource(Res.string.library_empty_lists),
            ) {
                PrimaryButton(
                    text = stringResource(Res.string.library_new_list),
                    leadingIcon = Plus,
                    onClick = onNewList,
                    enabled = newListEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }
    // One item, so the cards sit 12 apart as the design has them, closer than the grid's rows.
    fullSpanItem("lists", contentType = "lists") {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            for (list in summary.lists) {
                key(list.id) { LibraryListCard(list = list, onClick = { onOpenList(list.id) }) }
            }
        }
    }
    fullSpanItem("lists-footer") {
        LibraryListsFooter(listCount = summary.lists.size, listCap = summary.caps.lists, onNewList = onNewList)
    }
}

@Composable
private fun RowScope.NewListAction(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(Res.string.library_new_list)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(NewListTarget).pointerHoverIcon(PointerIcon.Hand),
    ) {
        Icon(imageVector = Plus, contentDescription = label, tint = foreground)
    }
}
