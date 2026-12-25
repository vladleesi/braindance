// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryRepository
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
