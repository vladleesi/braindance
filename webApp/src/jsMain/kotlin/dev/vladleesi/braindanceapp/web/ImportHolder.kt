// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.ui.library.ImportGate
import dev.vladleesi.braindanceapp.ui.library.ImportPlatform
import dev.vladleesi.braindanceapp.ui.library.ImportStep
import dev.vladleesi.braindanceapp.ui.library.ImportViewModel
import dev.vladleesi.braindanceapp.ui.library.setPlatformAndCopy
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

    // Without a picker or a list of titles to choose for, what searched for them goes before that shows.
    private val view =
        DerivedView(viewModel.state.value) { state ->
            val isHidden = state.gate != null && state.gate != ImportGate.Closed
            val isChoosing = state.step == ImportStep.Match || state.step == ImportStep.Review
            if (isHidden || (state.platform == null && !isChoosing)) search.clear()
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

    /** The platform and copy of every picked game, or null for one not given. */
    fun setPlatformAndCopy(
        platformId: Int?,
        ownedKind: String?,
        ownedPlaces: Array<String>,
    ) = viewModel.setPlatformAndCopy(platformId, ownedKind?.let { OwnedCopy(it, ownedPlaces.toList()) })

    /** [step] is `File` or `Paste`. */
    fun openSource(step: String) {
        search.clear()
        viewModel.listSteps.openSource(ImportStep.valueOf(step))
    }

    /** Whether the page holds a file or typed text, which closing it would lose. */
    fun keepText(isHeld: Boolean) = viewModel.listSteps.keepText(isHeld)

    fun askAboutText() = viewModel.listSteps.askAboutText()

    /** [source] is `file` or `paste`. False when a row breaks a rule of the reader, and then nothing is sent. */
    fun takeRows(
        source: String,
        rows: Array<ImportedRowInput>,
        isNewInput: Boolean,
    ): Boolean = viewModel.listSteps.useRows(source, rows.map { it.toRow() ?: return false }, isNewInput)

    fun lookUpAgain() = viewModel.listSteps.lookUpAgain()

    fun stopLookUp() = viewModel.listSteps.stopLookUp()

    /** The game for the title of [row], or none of them with null. */
    fun choose(
        row: Int,
        gameId: Int?,
    ) = viewModel.listSteps.choose(row, gameId)

    fun leaveRest() = viewModel.listSteps.leaveRest()

    fun changeGame(
        gameId: Int,
        newGameId: Int,
    ) = viewModel.listSteps.changeGame(gameId, newGameId)

    fun gameRows(): IntArray = viewModel.listSteps.gameRows().toIntArray()

    fun notSent(): IntArray = viewModel.listSteps.notSent().toIntArray()

    fun replaceExisting(isReplacing: Boolean) = viewModel.listSteps.replaceExisting(isReplacing)

    fun startImport() = viewModel.startImport()

    fun undoImport(importId: String) = viewModel.undoSteps.undo(importId)

    fun retryUndo() = viewModel.undoSteps.retry()

    fun closeUndo() = viewModel.undoSteps.close()

    fun leftUndo() = viewModel.undoSteps.leave()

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
