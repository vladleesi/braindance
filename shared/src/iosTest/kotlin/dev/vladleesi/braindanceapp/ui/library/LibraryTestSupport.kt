// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.remember
import dev.vladleesi.braindanceapp.data.auth.AuthState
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
import dev.vladleesi.braindanceapp.ui.screens.LibraryParts
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

private const val ADDED_AT = "2026-12-14T23:30:00.123456Z"

internal fun game(
    id: Long,
    name: String,
    status: LibraryStatus? = LibraryStatus.Playing,
    adult: Boolean = false,
    addedAt: String = ADDED_AT,
) = ShelfEntry(
    gameId = id,
    standing =
        when (status) {
            null -> GameStanding.NotInLibrary
            LibraryStatus.Wishlist -> GameStanding.OnWishlist
            else -> GameStanding.InCollection(status)
        },
    facts = LibraryGameFacts(name = name, coverUrl = null, release = null, adult = adult),
    addedAt = Instant.parse(addedAt),
    readSequence = 0,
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
            val owner = (fake.account.value as? AuthState.SignedIn)?.userId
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
    zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
): LibraryParts =
    LibraryParts(
        section = { section -> remember(section) { LibraryViewModel(section, repository, zone) } },
        list = { listId -> remember(listId) { LibraryListViewModel(listId, repository, zone) } },
        picker = { remember { CollectionPickerViewModel(repository) } },
        repository = repository,
        sync = sync,
    )
