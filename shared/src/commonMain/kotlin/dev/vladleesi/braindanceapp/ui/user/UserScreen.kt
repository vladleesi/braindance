// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.profile.ProfileGame
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.navigation.shareUrl
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.auth_error_unexpected
import dev.vladleesi.braindanceapp.resources.library_games_count
import dev.vladleesi.braindanceapp.resources.library_list_public_tag
import dev.vladleesi.braindanceapp.resources.library_sort_added
import dev.vladleesi.braindanceapp.resources.library_sort_label
import dev.vladleesi.braindanceapp.resources.library_sort_name
import dev.vladleesi.braindanceapp.resources.library_sort_release
import dev.vladleesi.braindanceapp.resources.overview_title
import dev.vladleesi.braindanceapp.resources.user_all
import dev.vladleesi.braindanceapp.resources.user_edit_profile
import dev.vladleesi.braindanceapp.resources.user_empty_games
import dev.vladleesi.braindanceapp.resources.user_empty_list
import dev.vladleesi.braindanceapp.resources.user_empty_lists
import dev.vladleesi.braindanceapp.resources.user_empty_overview
import dev.vladleesi.braindanceapp.resources.user_empty_status
import dev.vladleesi.braindanceapp.resources.user_empty_wishlist
import dev.vladleesi.braindanceapp.resources.user_error_network
import dev.vladleesi.braindanceapp.resources.user_error_rate_limited
import dev.vladleesi.braindanceapp.resources.user_error_unavailable
import dev.vladleesi.braindanceapp.resources.user_go_home
import dev.vladleesi.braindanceapp.resources.user_head_other
import dev.vladleesi.braindanceapp.resources.user_head_own
import dev.vladleesi.braindanceapp.resources.user_head_own_private
import dev.vladleesi.braindanceapp.resources.user_joined
import dev.vladleesi.braindanceapp.resources.user_list_byline
import dev.vladleesi.braindanceapp.resources.user_list_not_available
import dev.vladleesi.braindanceapp.resources.user_list_read_only
import dev.vladleesi.braindanceapp.resources.user_load_more
import dev.vladleesi.braindanceapp.resources.user_loading
import dev.vladleesi.braindanceapp.resources.user_more
import dev.vladleesi.braindanceapp.resources.user_not_available_body
import dev.vladleesi.braindanceapp.resources.user_not_available_title
import dev.vladleesi.braindanceapp.resources.user_open_settings
import dev.vladleesi.braindanceapp.resources.user_private_body
import dev.vladleesi.braindanceapp.resources.user_private_tag
import dev.vladleesi.braindanceapp.resources.user_private_title
import dev.vladleesi.braindanceapp.resources.user_report
import dev.vladleesi.braindanceapp.resources.user_report_body
import dev.vladleesi.braindanceapp.resources.user_report_subject
import dev.vladleesi.braindanceapp.resources.user_report_what_happened
import dev.vladleesi.braindanceapp.resources.user_retry
import dev.vladleesi.braindanceapp.resources.user_section_completed
import dev.vladleesi.braindanceapp.resources.user_section_lists
import dev.vladleesi.braindanceapp.resources.user_section_playing
import dev.vladleesi.braindanceapp.resources.user_section_wishlist
import dev.vladleesi.braindanceapp.resources.user_showing
import dev.vladleesi.braindanceapp.resources.user_tab_games
import dev.vladleesi.braindanceapp.resources.user_tab_lists
import dev.vladleesi.braindanceapp.resources.user_tab_wishlist
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.ui.common.ProjectUrls
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.Chip
import dev.vladleesi.braindanceapp.ui.components.PageAbove
import dev.vladleesi.braindanceapp.ui.components.PageHead
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.RunningHead
import dev.vladleesi.braindanceapp.ui.components.SeeAllButton
import dev.vladleesi.braindanceapp.ui.components.ShareButton
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.library.label
import dev.vladleesi.braindanceapp.ui.profile.OpenList
import dev.vladleesi.braindanceapp.ui.profile.ProfileAvatar
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileState
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileViewModel
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.Lock
import dev.vladleesi.braindanceapp.ui.style.icons.Pencil
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.formatShortDate
import dev.vladleesi.braindanceapp.utils.openExternalUrl
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Someone's public profile (WebMUser and the boards beside it), read from the API with no sign-in: its overview, its
 * Games, Wishlist, and Lists, and one of its lists. Nothing of it is stored on the device. The screen is the phone
 * layout at every width, in the page column. Other people's names and bios are drawn as plain text.
 */
@Composable
fun UserScreen(
    route: UserRoute,
    modifier: Modifier = Modifier,
) {
    val viewModel =
        koinViewModel<PublicProfileViewModel>(key = route.toString()) {
            parametersOf(route.handle, route.section, route.listId)
        }
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    UserContent(
        state = state,
        route = route,
        onBack = { navigator.goBack() },
        onSection = { section -> navigator.navigate(UserRoute(route.handle, section)) },
        onList = { listId -> navigator.navigate(UserRoute(route.handle, UserSection.Lists, listId)) },
        onGame = { gameId -> navigator.navigate(GameDetailsRoute(gameId.toInt())) },
        onEditProfile = { navigator.navigate(SettingsProfileRoute) },
        onHome = { navigator.navigate(BottomBarRoute.HomeRoute) },
        onStatus = viewModel::setStatus,
        onSort = viewModel::setSort,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

/**
 * What Share links to on a profile page: the profile or one of its parts, or the open list. A list's link holds the ID
 * its first page named, which is the first 8 characters or the whole ID, never the address as it was typed, so there is
 * no link ([shownList] is null) until that page has answered.
 */
internal fun userShareTarget(
    route: UserRoute,
    handle: String,
    shownList: ProfileList?,
    name: String,
): ShareTarget? =
    if (route.listId == null || shownList != null) {
        ShareTarget.UserProfile(handle, route.section, shownList?.linkId, name)
    } else {
        null
    }

@Suppress("LongParameterList")
@Composable
internal fun UserContent(
    state: PublicProfileState,
    route: UserRoute,
    onBack: () -> Unit,
    onSection: (UserSection) -> Unit,
    onList: (String) -> Unit,
    onGame: (Long) -> Unit,
    onEditProfile: () -> Unit,
    onHome: () -> Unit,
    onStatus: (LibraryStatus?) -> Unit,
    onSort: (LibrarySort) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state as? PublicProfileState.Ready
    val name =
        ready?.overview?.header?.name
            ?: (state as? PublicProfileState.OwnPrivate)?.profile?.let { it.displayName ?: it.handle }
    val handle =
        ready?.overview?.header?.handle ?: (state as? PublicProfileState.OwnPrivate)?.profile?.handle ?: route.handle
    val canShare = state is PublicProfileState.Ready || state is PublicProfileState.OwnPrivate
    val isOwn = ready?.isOwn == true || state is PublicProfileState.OwnPrivate
    val shownList = (ready?.list as? OpenList.Shown)?.list
    val listName = shownList?.name
    // Someone else's list is a page of its own: Back, its title, and Share (WebMListUser), with no Report.
    val isListPage = route.listId != null
    Column(modifier = modifier.fillMaxSize().background(background)) {
        SpacerStatusBarInsets()
        UserTopBar(
            title = if (isListPage) listName.orEmpty() else "",
            shareTarget =
                if (canShare) userShareTarget(route, handle, shownList, listName ?: name ?: handle) else null,
            // A list page has no Report, and the player's own profile has none either.
            reportOn = if (!isOwn && !isListPage) route else null,
            handle = handle,
            onEdit = if (isOwn) onEditProfile else null,
            onBack = onBack,
        )
        when (state) {
            PublicProfileState.Loading -> Placeholder()
            PublicProfileState.NotAvailable ->
                StateBlock(
                    title = stringResource(Res.string.user_not_available_title),
                    body = stringResource(Res.string.user_not_available_body),
                    action = stringResource(Res.string.user_go_home),
                    onAction = onHome,
                )
            is PublicProfileState.Failed -> FailureBlock(state.failure, onRetry)
            is PublicProfileState.OwnPrivate ->
                Column(
                    modifier = Modifier.pageColumn(pageGutter()).padding(top = Dimens.space1),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space5),
                ) {
                    RunningHead(text = stringResource(Res.string.user_head_own_private))
                    Header(
                        model =
                            HeaderModel(
                                name.orEmpty(),
                                handle,
                                null,
                                state.profile.bio,
                                stringResource(Res.string.user_private_tag),
                            ),
                    )
                    StateBlock(
                        title = stringResource(Res.string.user_private_title),
                        body = stringResource(Res.string.user_private_body),
                        action = stringResource(Res.string.user_open_settings),
                        onAction = onEditProfile,
                    )
                }
            is PublicProfileState.Ready ->
                ReadyContent(
                    state,
                    route,
                    isOwn,
                    onSection,
                    onList,
                    onGame,
                    onStatus,
                    onSort,
                    onLoadMore,
                    onRetry,
                )
        }
    }
}

/**
 * Back, the title of a list page, and on the right the round Edit for the owner, Share, and More for a visitor
 * (WebMUser, WebMListUser). [onEdit] is null where the page is not the player's own.
 */
@Suppress("LongParameterList")
@Composable
private fun UserTopBar(
    title: String,
    shareTarget: ShareTarget?,
    reportOn: UserRoute?,
    handle: String,
    onEdit: (() -> Unit)?,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = title,
        titleStyle = productType.h2Mobile,
        showBackButton = true,
        onBackButtonPressed = onBack,
        actions =
            if (shareTarget == null && onEdit == null) {
                null
            } else {
                {
                    // Each circle has 2 dp of its 48 dp target around it, so 4 dp more makes them 8 dp apart.
                    if (onEdit != null) {
                        EditProfileButton(onEdit)
                        Spacer(Modifier.width(Dimens.space1))
                    }
                    if (shareTarget != null) ShareButton(target = shareTarget)
                    if (reportOn != null && shareTarget != null) {
                        Spacer(Modifier.width(Dimens.space1))
                        ReportMenu(handle = handle, route = reportOn)
                    }
                }
            },
    )
}

/** The owner's Edit profile: a round pencil in the toolbar, in the same 44 dp circle as Share beside it. */
@Composable
private fun EditProfileButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Box(
            modifier = Modifier.size(Dimens.touchMin).background(control, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Pencil,
                contentDescription = stringResource(Res.string.user_edit_profile),
                tint = foreground,
                modifier = Modifier.size(Dimens.space5),
            )
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun ReadyContent(
    state: PublicProfileState.Ready,
    route: UserRoute,
    isOwn: Boolean,
    onSection: (UserSection) -> Unit,
    onList: (String) -> Unit,
    onGame: (Long) -> Unit,
    onStatus: (LibraryStatus?) -> Unit,
    onSort: (LibrarySort) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val overview = state.overview
    val header = overview.header
    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier.fillMaxSize(),
        // Its blocks are 28 dp apart, and a list's page keeps its own rhythm.
        contentPadding = PaddingValues(top = Dimens.space1),
        verticalArrangement = Arrangement.spacedBy(if (route.listId == null) PROFILE_BLOCK_GAP else Dimens.space5),
    ) {
        if (route.listId == null) {
            item {
                Column(
                    modifier = Modifier.pageColumn(pageGutter()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space5),
                ) {
                    RunningHead(
                        text = stringResource(if (isOwn) Res.string.user_head_own else Res.string.user_head_other),
                    )
                    Header(
                        model =
                            HeaderModel(
                                header.name,
                                header.handle,
                                header.joined,
                                header.bio,
                                if (isOwn) stringResource(Res.string.library_list_public_tag) else null,
                            ),
                    )
                }
            }
            // Edge to edge, so a tab that slides out is cut by the screen and not by the page's padding.
            item {
                Tabs(
                    current = route.section,
                    games = overview.games?.counts?.total,
                    wishlist = overview.wishlist?.count,
                    lists = overview.listCount,
                    onSection = onSection,
                )
            }
        }
        when {
            route.listId != null ->
                listPageItems(state, onGame, { onSection(UserSection.Overview) }, onLoadMore, onRetry)
            route.section == UserSection.Overview -> overviewItems(state, onSection, onList, onGame)
            route.section == UserSection.Lists ->
                listsItems(state.lists, onList, onLoadMore, onRetry)
            else -> gamesItems(state, route, onGame, onStatus, onSort, onLoadMore, onRetry)
        }
        item { Box(Modifier.size(Dimens.space18)) }
    }
}

/** What a profile's header shows: [joined] is null where it is not known, and [tag] says Public or Private. */
private data class HeaderModel(
    val name: String,
    val handle: String,
    val joined: String?,
    val bio: String?,
    val tag: String?,
)

@Composable
private fun Header(model: HeaderModel) {
    val (name, handle, joined, bio, tag) = model
    // WebMUser puts the picture's row and the bio 14 dp apart.
    Column(verticalArrangement = Arrangement.spacedBy(HEADER_GAP)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            ProfileAvatar(name = name, size = Dimens.space16 + Dimens.space2, fontSize = 28.sp)
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
                ) {
                    Text(
                        text = name,
                        style = productType.titleMobile,
                        color = foreground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    if (tag != null) Tag(text = tag)
                }
                val meta =
                    buildString {
                        append("@").append(handle)
                        if (joined != null) append(" · ").append(stringResource(Res.string.user_joined, joined))
                    }
                Text(text = meta, style = productType.caption, color = textMuted)
            }
        }
        if (!bio.isNullOrBlank()) Text(text = bio, style = productType.bodyMobile, color = foreground)
    }
}

@Composable
private fun Tabs(
    current: UserSection,
    games: Int?,
    wishlist: Int?,
    lists: Int,
    onSection: (UserSection) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = pageGutter())
                .semantics { contentDescription = "" },
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        Chip(
            text =
                stringResource(Res.string.overview_title),
            selected = current == UserSection.Overview,
            minHeight = TAB_HEIGHT,
            onClick = {
                onSection(UserSection.Overview)
            },
        )
        if (games != null) {
            Chip(
                text = stringResource(Res.string.user_tab_games),
                count = games,
                selected =
                    current == UserSection.Games,
                minHeight = TAB_HEIGHT,
                onClick = { onSection(UserSection.Games) },
            )
        }
        if (wishlist != null) {
            Chip(
                text = stringResource(Res.string.user_tab_wishlist),
                count = wishlist,
                selected =
                    current == UserSection.Wishlist,
                minHeight = TAB_HEIGHT,
                onClick = { onSection(UserSection.Wishlist) },
            )
        }
        Chip(
            text =
                stringResource(Res.string.user_tab_lists),
            count = lists,
            selected = current == UserSection.Lists,
            minHeight = TAB_HEIGHT,
            onClick = {
                onSection(UserSection.Lists)
            },
        )
    }
}

private fun LazyListScope.overviewItems(
    state: PublicProfileState.Ready,
    onSection: (UserSection) -> Unit,
    onList: (String) -> Unit,
    onGame: (Long) -> Unit,
) {
    val overview = state.overview
    val shared =
        overview.games?.playing.orEmpty() + overview.games?.completed.orEmpty() + overview.wishlist?.games.orEmpty()
    if (shared.isEmpty() && overview.lists.isEmpty()) {
        item {
            Text(
                text = stringResource(Res.string.user_empty_overview),
                style = productType.bodyMobile,
                color = textMuted,
                modifier = Modifier.pageColumn(pageGutter()),
            )
        }
        return
    }
    overview.games?.playing?.takeIf { it.isNotEmpty() }?.let { games ->
        item {
            Rail(
                Res.string.user_section_playing,
                games,
                { onSection(UserSection.Games) },
                onGame,
                RAIL_COVER_WIDTH,
            )
        }
    }
    overview.games?.completed?.takeIf { it.isNotEmpty() }?.let { games ->
        item { Rail(Res.string.user_section_completed, games, { onSection(UserSection.Games) }, onGame) }
    }
    if (overview.lists.isNotEmpty()) {
        item {
            Column(
                modifier = Modifier.pageColumn(pageGutter()),
                verticalArrangement = Arrangement.spacedBy(Dimens.space3),
            ) {
                // WebMUser draws no See all for Lists: they are one tab away.
                SectionTitle(stringResource(Res.string.user_section_lists), null)
                overview.lists.forEach { list -> ProfileListCard(list, onClick = { onList(list.id) }) }
            }
        }
    }
    overview.wishlist?.games?.takeIf { it.isNotEmpty() }?.let { games ->
        item { Rail(Res.string.user_section_wishlist, games, { onSection(UserSection.Wishlist) }, onGame) }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    onSeeAll: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touchMin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = productType.h2Mobile,
            color = foreground,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        // A text link with a chevron, as the board draws See all, in the 44 dp row.
        if (onSeeAll != null) SeeAllButton(sectionTitle = title, onClick = onSeeAll, color = textMuted)
    }
}

@Composable
private fun Rail(
    title: StringResource,
    games: List<ProfileGame>,
    onSeeAll: () -> Unit,
    onGame: (Long) -> Unit,
    coverWidth: Dp = RAIL_SMALL_COVER_WIDTH,
) {
    // The heading's text ends 19 dp above the covers: half of what the 44 dp row has left under it, and this gap.
    Column(verticalArrangement = Arrangement.spacedBy(RAIL_GAP)) {
        Box(modifier = Modifier.pageColumn(pageGutter())) { SectionTitle(stringResource(title), onSeeAll) }
        LazyRow(
            contentPadding = PaddingValues(horizontal = pageGutter()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            items(
                games,
                key = { it.gameId },
            ) { game -> GameTile(game, onGame, Modifier.width(coverWidth)) }
        }
    }
}

private fun LazyListScope.listsItems(
    lists: PagerState<ProfileList>,
    onList: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    pageItems(lists, onLoadMore, onRetry, emptyText = Res.string.user_empty_lists, itemKey = { it.id }) { list ->
        ProfileListCard(list, onClick = { onList(list.id) })
    }
}

@Suppress("LongParameterList")
private fun LazyListScope.gamesItems(
    state: PublicProfileState.Ready,
    route: UserRoute,
    onGame: (Long) -> Unit,
    onStatus: (LibraryStatus?) -> Unit,
    onSort: (LibrarySort) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val games = if (route.section == UserSection.Wishlist) state.wishlist else state.games
    if (route.section == UserSection.Games) statusChipsItem(state, onStatus)
    item {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = pageGutter()),
            horizontalArrangement = Arrangement.End,
        ) {
            SortMenu(current = games.sort, onSort = onSort)
        }
    }
    val empty =
        when {
            route.section == UserSection.Wishlist -> Res.string.user_empty_wishlist
            state.status != null -> Res.string.user_empty_status
            else -> Res.string.user_empty_games
        }
    pageItems(
        games,
        onLoadMore,
        onRetry,
        emptyText = empty,
        itemKey = { it.gameId },
        gridOf = GAME_COLUMNS,
    ) { game ->
        GameTile(game, onGame, Modifier)
    }
}

private const val GAME_COLUMNS = 3
private const val MORE_DOTS = 3
private const val PLACEHOLDER_KEY = "placeholder"
private const val FAILURE_KEY = "failure"
private const val EMPTY_KEY = "empty"
private const val ROW_KEY = "row"
private const val LIST_HEAD_KEY = "list-head"
private const val LIST_ABOUT_KEY = "list-about"
private const val READ_ONLY_KEY = "read-only"
private const val FOOTER_KEY = "footer"
private val RAIL_GAP = 11.dp
private val PROFILE_BLOCK_GAP = 28.dp
private val HEADER_GAP = 14.dp

/** Playing now has the larger covers (WebMUser), and Recently completed and Wishlist the smaller ones. */
private val RAIL_COVER_WIDTH = 140.dp
private val RAIL_SMALL_COVER_WIDTH = 116.dp
private val TAB_HEIGHT = 40.dp
private val STATE_TILE = 64.dp
private val STATE_TILE_RADIUS = 16.dp
private val STATE_ICON = 28.dp
private val MORE_DOT_SIZE = 4.dp
private val MORE_DOT_GAP = 4.dp

/**
 * Someone else's list as a page of its own (WebMListUser): the note, who made it with the count and when it
 * changed, the games in a grid of three, and the line saying only the owner can change it.
 */
private fun LazyListScope.listPageItems(
    state: PublicProfileState.Ready,
    onGame: (Long) -> Unit,
    onOwner: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val owner = state.overview.header.name
    when (val list = state.list) {
        is OpenList.Shown -> {
            item(key = LIST_HEAD_KEY, contentType = LIST_HEAD_KEY) {
                PageHead(above = PageAbove(owner, open = onOwner), modifier = Modifier.pageColumn(pageGutter()))
            }
            item(key = LIST_ABOUT_KEY, contentType = LIST_ABOUT_KEY) {
                ListAbout(list.list, owner, onOwner, Modifier.pageColumn(pageGutter()))
            }
            pageItems(
                state.games,
                onLoadMore,
                onRetry,
                emptyText = Res.string.user_empty_list,
                itemKey = { it.gameId },
                gridOf = GAME_COLUMNS,
                countWhenComplete = false,
            ) { game ->
                GameTile(game, onGame, Modifier)
            }
            item(key = READ_ONLY_KEY, contentType = READ_ONLY_KEY) {
                Text(
                    text = stringResource(Res.string.user_list_read_only, owner),
                    style = productType.caption,
                    color = textMuted,
                    modifier = Modifier.pageColumn(pageGutter()),
                )
            }
        }
        OpenList.NotAvailable ->
            item(key = EMPTY_KEY, contentType = EMPTY_KEY) {
                Text(
                    text = stringResource(Res.string.user_list_not_available),
                    style = productType.bodyMobile,
                    color = textMuted,
                    modifier = Modifier.pageColumn(pageGutter()),
                )
            }
        else -> item(key = PLACEHOLDER_KEY, contentType = PLACEHOLDER_KEY) { Placeholder() }
    }
}

/** Stands for the owner's name while the byline is formatted: the object replacement character, which no text holds. */
private const val OWNER_MARKER = '\uFFFC'

@Composable
private fun ListAbout(
    list: ProfileList,
    owner: String,
    onOwner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val games =
        pluralStringResource(Res.plurals.library_games_count, list.gameCount, list.gameCount.withThousandsSeparators())
    // WebMListUser: the note and the owner's row 14 dp apart, and 28 dp (this 8 and the list's 20) above the games.
    Column(
        modifier = modifier.padding(bottom = Dimens.space2),
        verticalArrangement = Arrangement.spacedBy(HEADER_GAP),
    ) {
        list.description?.let {
            Text(
                text = it,
                style = productType.bodyMobile.copy(lineHeight = 24.sp),
                color = textMuted,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2 + Dimens.micro),
        ) {
            ProfileAvatar(name = owner, size = Dimens.space8, fontSize = 14.sp)
            // The line is formatted with a marker where the owner's name goes, so the link spans the name itself and
            // not the same letters in "List by" or anywhere else.
            val template =
                stringResource(
                    Res.string.user_list_byline,
                    OWNER_MARKER.toString(),
                    games,
                    list.updatedOn.formatShortDate(),
                )
            val link =
                TextLinkStyles(
                    style =
                        SpanStyle(
                            color = foreground,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                        ),
                )
            Text(
                // The owner's name opens their profile.
                text =
                    buildAnnotatedString {
                        val start = template.indexOf(OWNER_MARKER)
                        append(template.replace(OWNER_MARKER.toString(), owner))
                        if (start >= 0) {
                            addLink(LinkAnnotation.Clickable("owner", link) { onOwner() }, start, start + owner.length)
                        }
                    },
                style = productType.caption.copy(fontSize = 13.sp, lineHeight = 19.5.sp),
                color = textMuted,
            )
        }
    }
}

/** The Games tab's status chips, as a row that scrolls sideways: All and the five statuses with their counts. */
private fun LazyListScope.statusChipsItem(
    state: PublicProfileState.Ready,
    onStatus: (LibraryStatus?) -> Unit,
) {
    item {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = pageGutter()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            val counts = state.overview.games?.counts
            Chip(
                text = stringResource(Res.string.user_all),
                count = counts?.total,
                selected = state.status == null,
                onClick = { onStatus(null) },
            )
            LibraryStatus.collection.forEach { status ->
                val count =
                    when (status) {
                        LibraryStatus.Playing -> counts?.playing
                        LibraryStatus.Completed -> counts?.completed
                        LibraryStatus.Backlog -> counts?.backlog
                        LibraryStatus.Paused -> counts?.paused
                        else -> counts?.dropped
                    }
                Chip(
                    text = status.label(),
                    count = count,
                    selected = state.status == status,
                    onClick = { onStatus(status) },
                )
            }
        }
    }
}

@Suppress("LongParameterList")
private fun <T> LazyListScope.pageItems(
    pager: PagerState<T>,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    emptyText: StringResource,
    itemKey: (T) -> Any,
    gridOf: Int = 1,
    // A list that is all there says nothing of its count, as on the web: its game count is in the byline.
    countWhenComplete: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    when (val phase = pager.phase) {
        PagerPhase.Loading -> item(key = PLACEHOLDER_KEY, contentType = PLACEHOLDER_KEY) { Placeholder() }
        is PagerPhase.Failed ->
            item(
                key = FAILURE_KEY,
                contentType = FAILURE_KEY,
            ) { FailureBlock(phase.failure, onRetry) }
        PagerPhase.Ready ->
            if (pager.items.isEmpty()) {
                item(key = EMPTY_KEY, contentType = EMPTY_KEY) {
                    Text(
                        text = stringResource(emptyText),
                        style = productType.bodyMobile,
                        color = textMuted,
                        modifier = Modifier.pageColumn(pageGutter()),
                    )
                }
            } else {
                val rows = pager.items.chunked(gridOf)
                // A row keeps its identity by its first item, so a page that loads or a sort that reorders does not
                // rebuild the rows that did not change.
                items(rows.size, key = { index -> itemKey(rows[index].first()) }, contentType = { ROW_KEY }) { index ->
                    Row(
                        modifier = Modifier.pageColumn(pageGutter()),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
                    ) {
                        rows[index].forEach { item -> Box(modifier = Modifier.weight(1f)) { content(item) } }
                        repeat(gridOf - rows[index].size) { Box(modifier = Modifier.weight(1f)) }
                    }
                }
                item(key = FOOTER_KEY, contentType = FOOTER_KEY) {
                    Column(
                        modifier = Modifier.pageColumn(pageGutter()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                    ) {
                        if (countWhenComplete || pager.items.size < pager.total) {
                            Text(
                                text =
                                    stringResource(
                                        Res.string.user_showing,
                                        pager.items.size.withThousandsSeparators(),
                                        pager.total.withThousandsSeparators(),
                                    ),
                                style = productType.caption,
                                color = textMuted,
                            )
                        }
                        when (val more = pager.more) {
                            PagerMore.Available, PagerMore.Loading ->
                                TonalButton(onClick = onLoadMore, enabled = more == PagerMore.Available) {
                                    Text(text = stringResource(Res.string.user_load_more), style = productType.label)
                                }
                            is PagerMore.Failed -> FailureBlock(more.failure, onRetry)
                            PagerMore.None -> Unit
                        }
                    }
                }
            }
    }
}

/** Sort: the order of a profile's games, from a menu. Someone else's list has no Sort (D22b). */
@Composable
private fun SortMenu(
    current: LibrarySort,
    onSort: (LibrarySort) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val added = stringResource(Res.string.library_sort_added)
    val name = stringResource(Res.string.library_sort_name)
    val release = stringResource(Res.string.library_sort_release)
    val labels = mapOf(LibrarySort.Added to added, LibrarySort.Name to name, LibrarySort.Release to release)
    Box {
        Chip(
            text = "${stringResource(Res.string.library_sort_label)} ${labels.getValue(current)}",
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            labels.forEach { (sort, label) ->
                DropdownMenuItem(
                    onClick = {
                        open = false
                        if (sort != current) onSort(sort)
                    },
                ) {
                    Text(text = label, style = productType.label)
                }
            }
        }
    }
}

@Composable
private fun GameTile(
    game: ProfileGame,
    onGame: (Long) -> Unit,
    modifier: Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier.cardClickable(interactionSource) { onGame(game.gameId) },
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        CardCover(
            imageUrl = game.coverUrl.orEmpty(),
            memoryCacheKey = "profile-${game.gameId}",
            contentDescription = game.name,
            aspectRatio = COVER_ASPECT_RATIO,
            interactionSource = interactionSource,
            titleOnPlate = true,
        )
        Text(
            text = game.name,
            style = productType.label.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        game.status?.let { Text(text = it.label(), style = productType.caption, color = textMuted) }
    }
}

@Composable
private fun Placeholder() {
    Column(
        modifier = Modifier.pageColumn(pageGutter()).semantics { contentDescription = "" },
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        Text(text = stringResource(Res.string.user_loading), style = productType.caption, color = textMuted)
        Box(Modifier.fillMaxWidth().size(height = 96.dp, width = 96.dp).background(control))
    }
}

@Composable
private fun StateBlock(
    title: String,
    body: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = Modifier.pageColumn(pageGutter()).padding(vertical = Dimens.space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        Box(
            modifier = Modifier.size(STATE_TILE).background(control, RoundedCornerShape(STATE_TILE_RADIUS)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Lock, contentDescription = null, tint = foreground, modifier = Modifier.size(STATE_ICON))
        }
        Text(text = title, style = productType.h3, color = foreground, modifier = Modifier.semantics { heading() })
        Text(text = body, style = productType.bodyMobile, color = textMuted, textAlign = TextAlign.Center)
        if (action != null) PrimaryButton(text = action, onClick = onAction)
    }
}

@Composable
private fun FailureBlock(
    failure: LibraryReadFailure,
    onRetry: () -> Unit,
) {
    val message =
        when (failure) {
            LibraryReadFailure.Network -> stringResource(Res.string.user_error_network)
            LibraryReadFailure.TooManyRequests -> stringResource(Res.string.user_error_rate_limited)
            LibraryReadFailure.Unavailable -> stringResource(Res.string.user_error_unavailable)
            else -> stringResource(Res.string.auth_error_unexpected)
        }
    Column(
        modifier = Modifier.pageColumn(pageGutter()).padding(vertical = Dimens.space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        Text(text = message, style = productType.bodyMobile, color = danger)
        TonalButton(onClick = onRetry) { Text(text = stringResource(Res.string.user_retry), style = productType.label) }
    }
}

/** More, on someone else's profile: Report, which opens an email to support with the profile's link in it. */
@Composable
private fun ReportMenu(
    handle: String,
    route: UserRoute,
) {
    var open by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val webOrigin = LocalAppEndpoints.current.webOrigin
    val address = ShareTarget.UserProfile(handle, route.section, route.listId, handle).shareUrl(webOrigin)
    val subject = stringResource(Res.string.user_report_subject)
    val body =
        stringResource(Res.string.user_report_body, address.orEmpty()) + "\n\n" +
            stringResource(Res.string.user_report_what_happened) +
            "\n"
    Box {
        val more = stringResource(Res.string.user_more)
        // A round button with three dots, as the board draws it, in the same round as Share beside it.
        IconButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = more },
        ) {
            // A 44 dp circle inside the button's 48 dp touch target, as Share beside it.
            Box(
                modifier = Modifier.size(Dimens.touchMin).background(control, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(MORE_DOT_GAP)) {
                    repeat(MORE_DOTS) { Box(Modifier.size(MORE_DOT_SIZE).background(foreground, CircleShape)) }
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                onClick = {
                    open = false
                    uriHandler.openExternalUrl(ProjectUrls.supportMail(subject, body))
                },
            ) {
                Text(text = stringResource(Res.string.user_report), style = productType.label)
            }
        }
    }
}

@Preview(name = "Profile", widthDp = 390, heightDp = 800)
@Composable
internal fun UserNotAvailablePreview() {
    BraindanceTheme {
        UserContent(
            state = PublicProfileState.NotAvailable,
            route = UserRoute("pixel_moth"),
            onBack = {},
            onSection = {},
            onList = {},
            onGame = {},
            onEditProfile = {},
            onHome = {},
            onStatus = {},
            onSort = {},
            onLoadMore = {},
            onRetry = {},
        )
    }
}
