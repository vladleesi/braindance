// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.js.JsExport

/**
 * The latest thing the library did or failed to do, for the whole page: "Added to Playing" with Undo, or why a change
 * did not save. It lives as long as the page, so a change that finishes after its screen is gone still says how it
 * ended, and Undo works from any screen. Only the latest notice can be taken back.
 */
@JsExport
class LibraryNotices internal constructor(
    private val repository: LibraryRepository,
    scope: CoroutineScope,
) {
    private val view = DerivedView(repository.notice.value) { it?.toView() }
    private val following: Job = view.follow(scope, repository.notice)

    val state: Observable<LibraryNoticeView?> = view.observable

    /** Takes back the change that notice [id] announced, if it is still the latest. */
    fun undo(id: Int) = repository.undo(id)

    /** Hides notice [id], so its Undo can no longer be used. */
    fun dismiss(id: Int) = repository.dismiss(id)

    internal fun dispose() = following.cancel()
}

/** The two ways the library can be shown: covers in a grid, or rows. */
@JsExport
enum class LibraryViewKind {
    Grid,
    List,
}

/**
 * The player's choice of grid or list for library pages, the one thing the web app remembers about the library in
 * the browser. It keeps no library data: the key holds one of two words, and anything else reads as the grid.
 */
@JsExport
class LibraryViewHolder internal constructor(
    private val storage: PreferenceStorage,
) {
    private val view = DerivedView(restore()) { it }

    val state: Observable<LibraryViewKind> = view.observable

    fun choose(choice: LibraryViewKind) {
        storage.set(KEY, if (choice == LibraryViewKind.List) LIST else GRID)
        view.publish(choice)
    }

    private fun restore(): LibraryViewKind =
        if (storage.get(KEY) == LIST) LibraryViewKind.List else LibraryViewKind.Grid

    internal companion object {
        const val KEY = "braindance.libraryView"
        private const val GRID = "grid"
        private const val LIST = "list"
    }
}
