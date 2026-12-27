// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_back_to_library
import dev.vladleesi.braindanceapp.resources.library_list_edit
import dev.vladleesi.braindanceapp.resources.library_list_empty
import dev.vladleesi.braindanceapp.resources.library_list_not_found
import dev.vladleesi.braindanceapp.resources.library_list_not_found_body
import dev.vladleesi.braindanceapp.resources.library_list_private
import dev.vladleesi.braindanceapp.resources.library_list_public_tag
import dev.vladleesi.braindanceapp.resources.library_list_title_fallback
import dev.vladleesi.braindanceapp.resources.library_no_match
import dev.vladleesi.braindanceapp.resources.library_session_unreadable
import dev.vladleesi.braindanceapp.system.LocalLibraryViewChoice
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.ShareButton
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.bleedPast
import dev.vladleesi.braindanceapp.ui.components.topBarActionInset
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.Pencil
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource

private const val NO_DIALOG = 0
private const val EDIT_DIALOG = 1
private const val DELETE_DIALOG = 2
private val EditTarget = 44.dp
private val EditIconSize = 20.dp

// The label and the description under the bar are 10 dp apart.
private val AboutGap = Dimens.space3 - Dimens.micro
private const val LINE_REFERENCE = "H"

@Composable
fun LibraryListScreen(
    route: LibraryListRoute,
    modifier: Modifier,
) {
    LibraryListScreen(route = route, modifier = modifier, parts = koinLibraryParts())
}

/**
 * One list: its name, description and count, a search and a sort, and its games as cards. Edit and delete are in a
 * dialog. A list that is gone, unknown or another account's reads "List not found", also live when it is deleted on
 * another device, and the dialogs close with it.
 */
@Composable
internal fun LibraryListScreen(
    route: LibraryListRoute,
    modifier: Modifier,
    parts: LibraryParts,
) {
    val account by parts.repository.account.collectAsStateWithLifecycle()
    // Another account is another screen: its search, sort, scroll and dialog are never restored from the account
    // before, also when this page was away while the accounts changed.
    key((account as? AuthState.SignedIn)?.userId) { LibraryListScreenBody(route, modifier, parts) }
}

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
private fun LibraryListScreenBody(
    route: LibraryListRoute,
    modifier: Modifier,
    parts: LibraryParts,
) {
    val navigator = LocalNavigator.current
    val viewChoice = LocalLibraryViewChoice.current
    val viewModel = parts.list(route.listId)
    val pickerModel = parts.picker()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val syncStatus by parts.sync.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val inputs = rememberSectionInputs(LibrarySort.Added)
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val focusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    var dialog by rememberSaveable { mutableIntStateOf(NO_DIALOG) }
    var menuOpen by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<PickerTarget?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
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
        firstCardVisible = {
            val firstId =
                state.pager.items
                    .firstOrNull()
                    ?.gameId
            firstId == null || gridState.layoutInfo.visibleItemsInfo.any { it.key == firstId }
        },
    )
    val searchHere = inputs.search.text.isNotEmpty()
    LaunchedEffect(searchHere) { if (!searchHere) searchActive = false }
    val account by parts.repository.account.collectAsStateWithLifecycle()
    val signedOut = account == AuthState.SignedOut
    // A restored dialog stays while the list is still being read. It closes when the list turns out to be gone, and
    // when the session ends.
    LaunchedEffect(state.notFound, signedOut) {
        if (state.notFound || signedOut) {
            dialog = NO_DIALOG
            menuOpen = false
        }
        if (signedOut) {
            target = null
            inputs.search.clearText()
            inputs.sort = inputs.default
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = menuOpen || searchActive,
        onBackCompleted = {
            if (menuOpen) {
                menuOpen = false
            } else {
                keyboard?.hide()
                focusManager.clearFocus()
                inputs.search.clearText()
            }
        },
    )
    val signedIn = state.account == LibraryAccount.SignedIn
    val header = state.header
    val summary = state.summary
    val pager = state.pager
    val firstFailure = pager.phase is PagerPhase.Failed && pager.items.isEmpty() && !state.notFound
    val loading =
        state.account == LibraryAccount.Unknown ||
            (signedIn && !state.notFound && !firstFailure && pager.isFirstLoad())
    val banner = rememberBanner(syncStatus, pager.reloadFailed, hasData = summary != null && !state.notFound)
    val retry = scope.libraryRetry(state.account, parts.sync, viewModel::retry, viewModel::refresh)
    val canEdit = signedIn && !state.notFound && header != null && summary?.lists?.any { it.id == route.listId } == true
    val title =
        when {
            state.notFound && signedIn -> stringResource(Res.string.library_list_not_found)
            header != null && signedIn -> header.name
            else -> stringResource(Res.string.library_list_title_fallback)
        }
    PullToRefresh(enabled = signedIn, onRefresh = {
        parts.sync.refreshNow()
        viewModel.refresh()
    }, modifier = modifier) {
        LibraryGrid(
            pager = pager.takeIf { signedIn && !state.notFound },
            skeleton = loading,
            gridState = gridState,
            mode = viewChoice.mode,
            onLoadMore = viewModel::loadMore,
            onRetryMore = viewModel::retry,
            header = { sidePadding ->
                listHeader(
                    sidePadding = sidePadding,
                    title = title,
                    state = state,
                    banner = banner,
                    loading = loading,
                    firstFailure = firstFailure,
                    canEdit = canEdit,
                    shareTarget = state.shareTarget(title),
                    onBack = navigator::goBack,
                    onEdit = { dialog = EDIT_DIALOG },
                    onSignIn = { navigator.navigate(SignInRoute) },
                    onDiscover = { navigator.navigate(BottomBarRoute.DiscoverRoute) },
                    onRetry = retry,
                    onBackToLibrary = {
                        navigator.goBack()
                        if (navigator.state.topLevelRoute != BottomBarRoute.LibraryRoute) {
                            navigator.navigate(BottomBarRoute.LibraryRoute)
                        }
                    },
                    toolbar = {
                        LibraryToolbar(
                            count = pager.toolbarCount(loading),
                            search = inputs.search,
                            sort = inputs.sort,
                            options = sortOptions(wishlist = false, onList = true),
                            onList = true,
                            onSort = { inputs.sort = it },
                            view = viewChoice.mode,
                            onView = viewChoice::choose,
                            menuOpen = menuOpen,
                            onMenuOpenChange = { menuOpen = it },
                            onSubmitSearch = { keyboard?.hide() },
                            onSearchFocusChanged = { searchActive = it || inputs.search.text.isNotEmpty() },
                        )
                    },
                )
            },
            card = { item ->
                val requester = focusRequesters.getOrPut(item.gameId) { FocusRequester() }
                LibraryGameEntry(
                    mode = viewChoice.mode,
                    item = item,
                    cardLabel = item.standing.label(),
                    showRelease = false,
                    onList = true,
                    onOpen = { id -> navigator.open(GameDetailsRoute(id.toInt())) },
                    onQuickAction = {
                        val list = header?.let { PickerListRef(route.listId, it.name) }
                        target = item.toPickerTarget(requester, list)
                    },
                    quickActionFocus = requester,
                )
            },
        )
    }
    CollectionPicker(
        target = target,
        viewModel = pickerModel,
        repository = parts.repository,
        onClose = { target = null },
    )
    if (dialog == EDIT_DIALOG && header != null && !signedOut) {
        ListFormDialog(
            mode = ListFormMode.Edit,
            initialName = header.name,
            initialDescription = header.description.orEmpty(),
            initialPublic = header.isPublic,
            onSubmit = { name, description, isPublic ->
                val problem = viewModel.edit(name, description)
                if (problem == null) {
                    if (isPublic != header.isPublic) viewModel.setPublic(isPublic)
                    dialog = NO_DIALOG
                }
                problem
            },
            onDismiss = { dialog = NO_DIALOG },
            onDelete = { dialog = DELETE_DIALOG },
        )
    }
    if (dialog == DELETE_DIALOG && header != null && !signedOut) {
        DeleteListDialog(
            listName = header.name,
            onConfirm = {
                dialog = NO_DIALOG
                if (viewModel.delete()) navigator.goBack()
            },
            onCancel = { dialog = NO_DIALOG },
        )
    }
}

/**
 * What Share links to for this list: its public address when the list and the profile are public, which holds
 * [LibraryListState.linkId] (the first 8 characters of the ID unless another list starts with them), and otherwise the
 * address that opens the list only for its owner, which always holds the whole ID.
 */
internal fun LibraryListState.shareTarget(title: String): ShareTarget =
    ShareTarget.LibraryList(listId = listId, name = title, publicHandle = publicHandle, publicListId = linkId)

@Suppress("LongParameterList", "LongMethod")
private fun LazyGridScope.listHeader(
    sidePadding: Dp,
    title: String,
    state: LibraryListState,
    banner: LibraryBannerKind?,
    loading: Boolean,
    firstFailure: Boolean,
    canEdit: Boolean,
    shareTarget: ShareTarget,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSignIn: () -> Unit,
    onDiscover: () -> Unit,
    onRetry: () -> Unit,
    onBackToLibrary: () -> Unit,
    toolbar: @Composable () -> Unit,
) {
    // One item with the status bar's room, so the grid's row gap does not open a second space above the bar.
    fullSpanItem("top-bar") {
        Column {
            SpacerStatusBarInsets()
            TopAppBar(
                title = title,
                titleStyle = MaterialTheme.typography.h2,
                showBackButton = true,
                onBackButtonPressed = onBack,
                modifier = Modifier.bleedPast(sidePadding),
                // Share and Edit, as on the web. Both need the list to be the player's own and known.
                actions = if (canEdit) ({ ListActions(shareTarget = shareTarget, onEdit = onEdit) }) else null,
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
            if (state.notFound) {
                blockItem("not-found") {
                    LibraryMessageBlock(
                        title = stringResource(Res.string.library_list_not_found),
                        body = stringResource(Res.string.library_list_not_found_body),
                    ) {
                        PrimaryButton(
                            text = stringResource(Res.string.library_back_to_library),
                            onClick = onBackToLibrary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                return
            }
            if (firstFailure) {
                blockItem("failure") { LibraryFailureBlock(onRetry = onRetry) }
                return
            }
            // The banner, the label and the description are known before the read, from the sync and the overview,
            // so they are drawn while the page loads, in the items they have after: nothing under them moves when the
            // games arrive.
            banner?.let { kind -> fullSpanItem("banner") { LibraryBanner(kind) } }
            state.header?.let { header ->
                fullSpanItem("about") { ListAbout(description = header.description, isPublic = header.isPublic) }
            }
            // The toolbar stays while the page loads, with a bar for its count, so the placeholders sit where the games
            // will.
            toolbarItem(loading = loading, toolbar = toolbar)
            if (loading) return
            val pager = state.pager
            if (pager.items.isEmpty() && pager.phase == PagerPhase.Ready) {
                blockItem("message") {
                    val text =
                        pager.query?.let { stringResource(Res.string.library_no_match, it) }
                            ?: stringResource(Res.string.library_list_empty)
                    LibraryMessageBlock(body = text)
                }
            }
        }
    }
}

/**
 * The list's Private label, then its description. A list without one keeps an empty line in its place, so every list's
 * toolbar starts at the same height. Every list is private for now.
 */
@Composable
private fun ListAbout(
    description: String?,
    isPublic: Boolean,
) {
    val style = productType.bodySmall
    // An empty text measures a little shorter than a line of text, so the line's height comes from measuring one, with
    // a reference character as Compose's own minLines does.
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val density = LocalDensity.current
    val oneLineHeight =
        remember(measurer, style, density) {
            with(density) {
                measurer
                    .measure(LINE_REFERENCE, style)
                    .size.height
                    .toDp()
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(AboutGap)) {
        Tag(
            text =
                stringResource(
                    if (isPublic) Res.string.library_list_public_tag else Res.string.library_list_private,
                ),
        )
        val shownDescription = description?.takeIf { it.isNotBlank() }
        Text(
            text = shownDescription.orEmpty(),
            style = style,
            color = textMuted,
            modifier =
                Modifier
                    .widthIn(max = Dimens.readableTextWidth)
                    .heightIn(min = oneLineHeight)
                    // The empty line is only space: a screen reader skips it.
                    .then(if (shownDescription == null) Modifier.clearAndSetSemantics {} else Modifier),
        )
    }
}

@Composable
private fun RowScope.ListActions(
    shareTarget: ShareTarget,
    onEdit: () -> Unit,
) {
    // The same circle as Back and Edit, 8 dp before Edit.
    ShareButton(
        target = shareTarget,
        backgroundColor = navBar,
        modifier = Modifier.size(EditTarget).clip(CircleShape),
    )
    Spacer(Modifier.width(Dimens.space2))
    EditAction(onEdit)
}

@Composable
private fun RowScope.EditAction(onClick: () -> Unit) {
    val label = stringResource(Res.string.library_list_edit)
    // The same circle as the Back button on the other side of the bar.
    IconButton(
        onClick = onClick,
        modifier =
            Modifier
                // The bar leaves room for an icon inside its target, and this circle is the target.
                .padding(end = topBarActionInset)
                .size(EditTarget)
                .clip(CircleShape)
                .background(navBar)
                .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Icon(
            imageVector = Pencil,
            contentDescription = label,
            tint = foreground,
            modifier = Modifier.size(EditIconSize),
        )
    }
}
