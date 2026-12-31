// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.library.ImportPlatform
import dev.vladleesi.braindanceapp.ui.library.ImportViewModel
import kotlin.js.JsExport

/**
 * The import of games, one for the whole page: the page that shows it may go and come back, and the picks stay. See
 * the shared [ImportViewModel] for its rules.
 */
@JsExport
class ImportHolder internal constructor(
    importViewModel: ImportViewModel,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("import") { importViewModel }

    /** The import's own search, so that the header's keeps its text. */
    val search: SearchHolder = SearchHolder { importViewModel.search }

    // No platform means no picker: the picks are hidden or gone, and what searched for them goes before that shows.
    private val view =
        DerivedView(viewModel.state.value) { state ->
            if (state.platform == null) search.clear()
            ImportView(state)
        }

    val state: Observable<ImportView> = view.observable

    private var shown = false

    init {
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

    /** Called each time the page shows: loads on the first, and asks again what may have changed on later ones. */
    fun show() {
        if (shown) viewModel.refresh() else viewModel.load()
        shown = true
    }

    /** [platform] is the name of a shared `ImportPlatform`. */
    fun choosePlatform(platform: String) {
        search.clear()
        viewModel.choosePlatform(ImportPlatform.valueOf(platform))
    }

    fun loadPopular() = viewModel.loadPopular()

    fun toggle(gameId: Int) = viewModel.toggle(gameId)

    fun next() = viewModel.next()

    fun back() = viewModel.back()

    fun answer(status: String) = withStatus(status) { viewModel.answer(it) }

    /** Gives one game of the review its own [status], or leaves it out with null. */
    fun change(
        gameId: Int,
        status: String?,
    ) {
        if (status == null) viewModel.change(gameId, null) else withStatus(status) { viewModel.change(gameId, it) }
    }

    fun putBack(gameId: Int) = viewModel.putBack(gameId)

    fun startImport() = viewModel.startImport()

    fun saveRest() = viewModel.saveRest()

    fun retryPostponed() = viewModel.retryPostponed()

    fun stop() = viewModel.stop()

    fun stopHere() = viewModel.stopHere()

    fun leave() {
        search.clear()
        viewModel.leave()
    }

    fun leftDone() = viewModel.leftDone()

    fun warnsBeforeClosing(): Boolean = viewModel.warnsBeforeClosing()

    fun keepsHiddenPicks(): Boolean = viewModel.keepsHiddenPicks()

    internal fun dispose() {
        search.dispose()
        scope.dispose()
    }

    private fun withStatus(
        apiName: String,
        use: (LibraryStatus) -> Unit,
    ) {
        LibraryStatus.fromApiName(apiName)?.let(use)
    }
}
