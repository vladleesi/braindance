// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.LibraryException
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.search.SearchState
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

/**
 * The steps only a file or a pasted list takes: reading it, looking its titles up, and choosing games for the ones that
 * are not clear. They work on the draft and the runs of [page], under its rules.
 */
class ImportListSteps internal constructor(
    private val page: ImportViewModel,
    private val remote: LibraryRemote,
) {
    private val matcher = ImportMatcher(remote, page.time)
    private val draft get() = page.draft

    /** Shows the page that takes a file, or with [ImportStep.Paste] a typed list. */
    fun openSource(step: ImportStep) {
        val isSource = step == ImportStep.File || step == ImportStep.Paste
        val isAsked = draft.step == ImportStep.Platform || draft.step == ImportStep.Pick
        if (!isAsked || !isSource || !page.canMatch) return
        draft.openedFrom = draft.step
        draft.entry = step
        draft.step = step
        page.publish()
    }

    /** The page holds a file or typed text, which leaving would lose. */
    fun keepText(isHeld: Boolean) {
        draft.holdsText = isHeld
        page.publish()
    }

    /** The file or list was read, and the player is asked what it leaves unclear. */
    fun askAboutText() {
        if (draft.step != ImportStep.File && draft.step != ImportStep.Paste) return
        draft.step = ImportStep.Questions
        page.publish()
    }

    /**
     * Takes the rows of a file or list, named [source] as the server names it, and looks their games up. False, with
     * nothing sent, when a row breaks a rule that the page's reader keeps. [isNewInput] says that they are of another
     * file or list than the rows before, and not those edited, so nothing chosen by hand for those counts for these.
     */
    fun useRows(
        source: String,
        rows: List<ImportedRow>,
        isNewInput: Boolean,
    ): Boolean {
        if (draft.step != ImportStep.Questions) return true
        val latest = currentLocalDate(page.clock).plus(1, DateTimeUnit.DAY)
        if (rows.any { !it.isValid(latest) } || rows.distinctBy { it.row }.size != rows.size) return false
        draft.startFrom(source)
        if (isNewInput) {
            draft.changes.clear()
            draft.imports.choices.clear()
        }
        draft.imports.rows = rows
        draft.imports.askAgain()
        draft.step = ImportStep.LookingUp
        lookUp()
        return true
    }

    /** "Try again", "Go on" and "Try these again": asks for what has no answer. */
    fun lookUpAgain() {
        val isWaiting = draft.step == ImportStep.LookingUp || draft.step == ImportStep.Match
        if (!isWaiting || draft.looking) return
        draft.imports.askAgain()
        lookUp()
    }

    fun stopLookUp() {
        if (!draft.looking) return
        page.endLookUp()
        draft.stop = ImportStopReason.Player
        page.publish()
    }

    /**
     * The player's game for the title of [row], by its ID on the page, or none with null. The review takes it too, for
     * a title it lists as left out.
     */
    fun choose(
        row: Int,
        gameId: Int?,
    ) {
        val inReview = draft.step == ImportStep.Review && draft.source != null
        if (draft.step != ImportStep.Match && !inReview) return
        val game = gameId?.let { shown(it) ?: return }
        draft.imports.choose(row, game)
        if (inReview) page.reviewChanged()
        page.publish()
    }

    /** Leaves out every title still to choose a game for. */
    fun leaveRest() {
        if (draft.step != ImportStep.Match) return
        draft.imports.leaveRest()
        page.publish()
    }

    /** "Change the game" of a row of the review, to a game that shows on the page. */
    fun changeGame(
        gameId: Int,
        newGameId: Int,
    ) {
        if (draft.step != ImportStep.Review || draft.source == null) return
        val game = shown(newGameId)?.takeIf { newGameId != gameId } ?: return
        // The status the player gave the row goes with it, unless it joins a row that is there already.
        if (newGameId !in draft.imported && gameId in draft.changes) draft.changes[newGameId] = draft.changes[gameId]
        draft.imports.change(gameId, game)
        page.reviewChanged()
        page.publish()
    }

    /** Which row of the file became which game, for the download of what did not get in. */
    fun gameRows(): List<Int> = draft.imports.gameRows()

    /** The games a stop gave up before they were sent. */
    fun notSent(): List<Int> = draft.notSent()

    /** Whether games already in the library take what the file says about them. */
    fun replaceExisting(isReplacing: Boolean) {
        if (draft.step != ImportStep.Review) return
        draft.replacing = isReplacing
        page.publish()
    }

    /** A game offered for a title or found by the page's search. */
    private fun shown(gameId: Int): GameCardModel? {
        val found = (page.search.state.value as? SearchState.Results)?.games.orEmpty()
        return (found + draft.imports.questions().flatMap { it.games }).firstOrNull { it.id == gameId }
    }

    private fun lookUp() {
        val current = draft
        val number = ++page.runs
        current.looking = true
        current.stop = null
        current.retryAt = null
        current.stopped = CompletableDeferred()
        page.publish()
        // A session that ends or is replaced ends the run by its number, so no session key is compared here.
        page.viewModelScope.launch { findGames(current) { number == page.runs } }
    }

    private suspend fun findGames(
        current: ImportDraft,
        isCurrent: () -> Boolean,
    ) {
        if (current.imports.toAsk().isNotEmpty()) {
            val stop = askServer(current, isCurrent)
            if (!isCurrent()) return
            if (stop != null) return stopLookingAt(stop)
        }
        current.looking = false
        current.waiting = false
        if (current.step == ImportStep.LookingUp) showWhatWasFound()
        page.publish()
    }

    private suspend fun askServer(
        current: ImportDraft,
        isCurrent: () -> Boolean,
    ): MatchStop? {
        val info =
            try {
                remote.imports()
            } catch (error: LibraryException) {
                return MatchStop(error.problem.toStopReason())
            }
        if (!isCurrent()) return null
        val limits = info.limits
        if (!info.open || !limits.canMatch) return MatchStop(ImportStopReason.Off)
        page.closed = false
        return matcher.run(
            rows = current.imports,
            limits = limits,
            mayAttempt = isCurrent,
            wait = { pause, isForTurn ->
                current.waiting = isForTurn
                page.publish()
                withTimeoutOrNull(pause) { current.stopped.await() }
            },
            answered = {
                current.waiting = false
                page.publish()
            },
        )
    }

    private fun stopLookingAt(stop: MatchStop) {
        draft.stopLooking(stop.reason)
        draft.retryAt = stop.retryAfter?.let { page.clock.now() + it }
        if (stop.reason == ImportStopReason.Off) page.closed = true
        page.publish()
        page.endSessionAt(stop.reason)
    }

    /** The titles to choose a game for, or the review when there are none. */
    internal fun showWhatWasFound() {
        if (draft.imports.questions().isEmpty()) page.review() else draft.step = ImportStep.Match
    }
}
