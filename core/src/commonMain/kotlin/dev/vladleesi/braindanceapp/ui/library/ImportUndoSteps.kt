// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.LibraryException
import dev.vladleesi.braindanceapp.data.library.LibraryProblem
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.RecentImport
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The imports the account made lately, and the undo of one of them. One request is out at a time, the same one until
 * the server says it is done, so a lost answer loses nothing and counts nothing twice. It stops when the page is left
 * and asks nothing by itself after that.
 */
class ImportUndoSteps internal constructor(
    private val page: ImportViewModel,
    private val library: LibraryRemote,
    private val held: RemoteLibraryRepository,
) {
    internal var recent: List<RecentImport> = emptyList()
    internal var state: ImportUndoState? = null
        private set

    /** Grows with every run that starts and every run that is ended. */
    private var runs = 0
    private var request: Job? = null

    /**
     * The import of the result on screen, when undoing it takes back all of it: every batch of it was answered, under
     * one id, and the server still offers it.
     */
    internal fun offered(): RecentImport? {
        val draft = page.draft
        val isWhole = draft.step == ImportStep.Done && draft.uncertain.isEmpty() && !draft.split
        return recent.firstOrNull { isWhole && it.id == draft.importId && it.undoUntil != null }
    }

    fun undo(importId: String) {
        val step = page.draft.step
        // A switched off import offers what can be undone over whatever step the draft is at.
        val isOffered = page.closed || step == ImportStep.Platform || step == ImportStep.Done
        if (state?.running == true || !isOffered) return
        state = ImportUndoState(importId)
        run()
    }

    /** "Try again" goes on with the same import. */
    fun retry() {
        val current = state ?: return
        val isOver = current.progress?.done == true || current.unavailable
        if (!current.running && !isOver) run()
    }

    /**
     * Leaves what is not undone as it is, or closes the result. A result page under it says what is no longer true, so
     * the first screen follows.
     */
    fun close() {
        if (state == null) return
        runs += 1
        state = null
        if (page.draft.step == ImportStep.Done) return page.leave()
        page.publish()
        loadRecent()
    }

    /** The page was left. A run stops, and a result that was seen is closed. */
    fun leave() {
        val current = state ?: return
        if (current.progress?.done == true || current.unavailable) return close()
        stop(null)
        page.publish()
    }

    internal fun stop(reason: ImportStopReason?) {
        runs += 1
        // The request that is out may still take games back.
        state = state?.takeIf { it.running }?.copy(running = false, stop = reason, unsure = true) ?: state
    }

    /** Another account's imports are not this one's. */
    internal fun reset(isSameAccount: Boolean) {
        runs += 1
        state = null
        if (!isSameAccount) recent = emptyList()
    }

    /** Asks which imports can be undone, for the account and draft of this moment. */
    internal fun loadRecent() {
        val draft = page.draft
        val key = page.sessions.sessionKey()
        page.viewModelScope.launch {
            val answer =
                try {
                    library.imports().recent
                } catch (error: LibraryException) {
                    return@launch
                }
            if (draft !== page.draft || key != page.sessions.sessionKey()) return@launch
            recent = answer
            page.publish()
        }
    }

    private fun run() {
        val importId = state?.importId ?: return
        val number = ++runs
        state = state?.copy(running = true, stop = null, retryAt = null)
        page.publish()
        val previous = request
        request =
            page.viewModelScope.launch {
                // A request that was given up may still be out.
                previous?.join()
                var busy = 0
                while (number == runs) {
                    val problem =
                        try {
                            val progress = library.undoImport(importId)
                            // Also for a run that was given up: the server took games back whoever still waits.
                            noteUndone()
                            val isCurrent = number == runs
                            state =
                                state?.takeIf { it.importId == importId }?.let {
                                    it.copy(progress = progress, running = isCurrent && !progress.done, unsure = false)
                                } ?: state
                            page.publish()
                            if (!isCurrent) break
                            busy = 0
                            if (progress.done) return@launch loadRecent()
                            continue
                        } catch (error: LibraryException) {
                            error.problem
                        }
                    val isBusy = (problem as? LibraryProblem.Unavailable)?.code == LIBRARY_BUSY
                    if (number == runs && isBusy && busy++ < BUSY_ATTEMPTS) {
                        delay(BUSY_PAUSE)
                        continue
                    }
                    // An answer that was lost may stand for games taken back, also after the run was given up.
                    noteUndone()
                    if (number != runs) break
                    return@launch failed(problem)
                }
            }
    }

    private fun failed(problem: LibraryProblem) {
        val reason = problem.toStopReason()
        val unavailable = (problem as? LibraryProblem.Conflict)?.code == UNAVAILABLE
        // Only a refusal and a busy library say that nothing was taken back. Any other failure may follow a write.
        val isLost =
            problem == LibraryProblem.Network ||
                problem is LibraryProblem.Unknown ||
                (problem is LibraryProblem.Unavailable && problem.code != LIBRARY_BUSY)
        state =
            state?.copy(
                running = false,
                stop = reason,
                retryAt = (problem as? LibraryProblem.RateLimited)?.retryAfter?.let { page.clock.now() + it },
                unavailable = unavailable,
                unsure = isLost || state?.unsure == true,
            )
        page.publish()
        page.endSessionAt(reason)
        if (unavailable) loadRecent()
    }

    /** Games changed that no answer names, so neither the library nor the picker trusts what it holds. */
    private fun noteUndone() {
        page.standings.clear()
        held.noteUndone()
    }

    private companion object {
        val BUSY_PAUSE = 2.seconds
        const val BUSY_ATTEMPTS = 2
        const val LIBRARY_BUSY = "library_busy"
        const val UNAVAILABLE = "undo_unavailable"
    }
}
