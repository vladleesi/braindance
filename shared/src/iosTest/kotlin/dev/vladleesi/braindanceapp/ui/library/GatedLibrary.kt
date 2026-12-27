// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.ListGamesResult
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import kotlinx.coroutines.CompletableDeferred

/**
 * A library whose first page and next pages, of a shelf or a list, answer only when a test lets them, so a screen can
 * be looked at while it waits. Everything else is [inner]'s.
 */
internal class GatedLibrary(
    private val inner: LibraryRepository,
    /** What a first page waits for. A test may swap in a fresh one to hold a later read, as after a restoration. */
    var firstPage: CompletableDeferred<Unit> = CompletableDeferred(),
    val nextPage: CompletableDeferred<Unit> = CompletableDeferred(),
) : LibraryRepository by inner {
    override suspend fun shelf(request: ShelfRequest): LibraryRead<LibraryPage<ShelfEntry>> {
        if (request.cursor == null) firstPage.await() else nextPage.await()
        return inner.shelf(request)
    }

    override suspend fun listGames(request: ListRequest): LibraryRead<ListGamesResult> {
        if (request.cursor == null) firstPage.await() else nextPage.await()
        return inner.listGames(request)
    }
}
