// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ListSummary
import dev.vladleesi.braindanceapp.data.repository.ShelfEntry
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.persistence.library.SyncResult
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import dev.vladleesi.braindanceapp.ui.components.LocalModalCover
import dev.vladleesi.braindanceapp.ui.components.ModalCover
import dev.vladleesi.braindanceapp.ui.screens.LibraryParts
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A sync whose status a test sets and whose triggers it counts. */
internal class FakeLibrarySync(
    private val log: MutableList<String> = mutableListOf(),
) : LibrarySync {
    val mutableStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    override val status: StateFlow<SyncStatus> = mutableStatus
    var foregrounds = 0
    var backgrounds = 0
    var refreshes = 0

    override fun foreground() {
        foregrounds += 1
    }

    override fun background() {
        backgrounds += 1
    }

    override suspend fun refreshNow(): SyncResult {
        refreshes += 1
        log += "refreshNow"
        return SyncResult.Synced
    }
}

internal fun game(
    id: Long,
    name: String,
    status: LibraryStatus? = LibraryStatus.Playing,
    adult: Boolean = false,
) = ShelfEntry(
    gameId = id,
    standing =
        when (status) {
            null -> GameStanding.NotInLibrary
            LibraryStatus.Wishlist -> GameStanding.OnWishlist
            else -> GameStanding.InCollection(status)
        },
    facts = LibraryGameFacts(name = name, coverUrl = null, release = null, adult = adult),
)

internal fun summary(
    playing: Int = 0,
    completed: Int = 0,
    wishlist: Int = 0,
    lists: List<ListSummary> = emptyList(),
    listCap: Int = 50,
): LibrarySummary {
    val base = FakeLibraryRepository.emptySummary()
    return base.copy(
        counts = base.counts + (LibraryStatus.Playing to playing) + (LibraryStatus.Completed to completed),
        collectionTotal = playing + completed,
        wishlistCount = wishlist,
        lists = lists,
        caps = base.caps.copy(lists = listCap),
    )
}

internal fun list(
    id: String,
    name: String,
    games: Int = 0,
) = ListSummary(id = id, name = name, description = null, gameCount = games, coverUrls = emptyList())

/** A fake whose shelves hold [entries] for the first account, and whose overview is [summary]. */
internal fun fakeLibrary(
    summary: LibrarySummary? = summary(playing = 2),
    entries: List<ShelfEntry> = emptyList(),
): FakeLibraryRepository =
    FakeLibraryRepository(initialSummary = summary).also { fake ->
        // The games are the first account's: another account's shelves are empty.
        fake.shelfPage = { request ->
            val owner = (fake.account.value as? dev.vladleesi.braindanceapp.data.auth.AuthState.SignedIn)?.userId
            val matching =
                if (owner != "ann") {
                    emptyList()
                } else {
                    entries.filter { entry ->
                        val standing = entry.standing
                        when {
                            request.wishlist -> standing == GameStanding.OnWishlist
                            request.status != null -> standing == GameStanding.InCollection(request.status)
                            else -> standing is GameStanding.InCollection
                        }
                    }
                }
            val filtered =
                request.query?.let { query ->
                    matching.filter {
                        it.facts
                            ?.name
                            .orEmpty()
                            .contains(query, true)
                    }
                }
                    ?: matching
            LibraryRead.Value(LibraryPage(filtered, filtered.size, null))
        }
    }

internal fun libraryParts(
    repository: LibraryRepository,
    sync: FakeLibrarySync = FakeLibrarySync(),
): LibraryParts =
    LibraryParts(
        section = { section -> remember(section) { LibraryViewModel(section, repository) } },
        list = { listId -> remember(listId) { LibraryListViewModel(listId, repository) } },
        picker = { remember { CollectionPickerViewModel(repository) } },
        repository = repository,
        sync = sync,
    )

/** What a screen needs around it: a navigator, Back, and the cover that dialogs and the picker register with. */
@OptIn(ExperimentalTestApi::class)
internal class ScreenHarness(
    val topLevel: BottomBarRoute = BottomBarRoute.LibraryRoute,
) {
    val navigator =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(topLevel),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )
    val cover = ModalCover()
    private val dispatcher = NavigationEventDispatcher()
    val back = DirectNavigationEventInput().also(dispatcher::addInput)
    private val lifecycleOwner =
        object : LifecycleOwner {
            override val lifecycle: Lifecycle get() = this@ScreenHarness.lifecycle
        }

    /** The screen's lifecycle: resumed from the start, and a test moves it to pause the app. */
    val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(lifecycleOwner)

    init {
        lifecycle.currentState = Lifecycle.State.RESUMED
    }

    fun stack(tab: NavKey = topLevel): List<NavKey> =
        navigator.state.backStacks
            .getValue(tab)
            .toList()

    fun ComposeUiTest.show(content: @Composable () -> Unit) {
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        setContent {
            CompositionLocalProvider(
                LocalNavigator provides navigator,
                LocalModalCover provides cover,
                LocalNavigationEventDispatcherOwner provides owner,
                LocalLifecycleOwner provides lifecycleOwner,
            ) {
                BraindanceTheme { content() }
            }
        }
    }
}
