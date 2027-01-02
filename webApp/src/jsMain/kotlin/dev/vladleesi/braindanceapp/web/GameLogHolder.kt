// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.ui.library.GameLogViewModel
import kotlin.js.JsExport

/**
 * The log of the game one page shows: the line that sums it up, and its editor. Values are chosen by the names of the
 * shared enums, and a status by the server's name. See the shared [GameLogViewModel] for its rules.
 */
@JsExport
class GameLogHolder internal constructor(
    private val viewModel: GameLogViewModel,
) {
    private val view = DerivedView(viewModel.state.value, ::GameLogView)
    private val lineView = DerivedView(viewModel.line.value) { line -> line?.let(::LogLineView) }

    val state: Observable<GameLogView> = view.observable

    /** Null while the page shows no line: for a game outside the collection, or one not known yet. */
    val line: Observable<LogLineView?> = lineView.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.state)
        lineView.follow(viewModel.viewModelScope, viewModel.line)
    }

    fun open() = viewModel.open()

    fun retry() = viewModel.retry()

    fun setVerdict(verdict: String) = viewModel.setVerdict(LogVerdict.valueOf(verdict))

    fun setStatus(status: String) {
        LibraryStatus.fromApiName(status)?.let(viewModel::setStatus)
    }

    /** Null is the base game. */
    fun setEdition(editionId: String?) = viewModel.setEdition(editionId?.toLong())

    fun chooseCopyKind(kind: String) = viewModel.chooseCopyKind(CopyKind.valueOf(kind))

    fun togglePlace(place: String) = viewModel.togglePlace(CopyPlace.valueOf(place))

    fun setPlatform(platformId: Int) = viewModel.setPlatform(platformId)

    fun setHours(text: String) = viewModel.setHours(text)

    /** A day as "2026-12-30", or empty for none. */
    fun setStartedOn(day: String) = viewModel.setStartedOn(day.ifEmpty { null })

    fun setFinishedOn(day: String) = viewModel.setFinishedOn(day.ifEmpty { null })

    fun setAllAchievements(on: Boolean) = viewModel.setAllAchievements(on)

    fun setNotes(text: String) = viewModel.setNotes(text)

    fun save() = viewModel.save()

    /** [unfinished] says a field holds what only the page can see, such as half a date. */
    fun close(unfinished: Boolean) = viewModel.close(unfinished)

    fun keepEditing() = viewModel.keepEditing()

    fun discard() = viewModel.discard()

    fun remove(unfinished: Boolean) = viewModel.remove(unfinished)
}
