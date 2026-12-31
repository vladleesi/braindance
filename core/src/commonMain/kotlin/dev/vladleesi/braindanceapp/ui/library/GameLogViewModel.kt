// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.CopyRules
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryMemory
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * The log of the game one page shows: the line that sums it up, and its editor. [game] is null while the page loads.
 * The editor reads the entry when it opens, sends only the fields the player touched with the version it read, and
 * closes when the account or the release it was opened for is gone.
 */
class GameLogViewModel(
    private val game: StateFlow<LogGame?>,
    private val logs: GameLogs,
    private val repository: LibraryRepository,
    private val today: () -> LocalDate = { currentLocalDate() },
) : ViewModel() {
    private val mutableState = MutableStateFlow<GameLogState>(GameLogState.Closed())
    val state: StateFlow<GameLogState> = mutableState.asStateFlow()

    /** Null for a game outside the collection, one not known yet, and a guest. */
    val line: StateFlow<LogLine?> =
        combine(repository.account, repository.memory, game, ::lineOf)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var openedBy: String? = null
    private var work: Job? = null
    private var savedCount = 0

    init {
        viewModelScope.launch {
            repository.account.collect { account ->
                if (account.userId() != openedBy) closeNow()
            }
        }
        viewModelScope.launch {
            game.collect { shown ->
                val open = mutableState.value.game()
                if (shown != null && open != null && shown.id != open.id) closeNow()
            }
        }
    }

    fun open() {
        val shown = game.value ?: return
        val user = repository.account.value.userId() ?: return
        if (mutableState.value !is GameLogState.Closed) return
        val standing =
            repository.memory.value.games[shown.id]
                ?.standing
        if (standing !is GameStanding.InCollection) return
        openedBy = user
        read(shown)
    }

    /** Tries again after the log could not be read. */
    fun retry() {
        val failed = mutableState.value as? GameLogState.Failed ?: return
        read(failed.game)
    }

    fun setVerdict(verdict: LogVerdict) = edit { copy(rating = verdict.apiName.takeIf { it != rating }) }

    fun setStatus(status: LibraryStatus) = edit { copy(status = status) }

    /** [editionId] is null for the base game. */
    fun setEdition(editionId: Long?) = edit { copy(editionId = editionId) }

    fun chooseCopyKind(kind: CopyKind) = edit { copy(copy = CopyRules.chooseKind(copy, kind)) }

    fun togglePlace(place: CopyPlace) = edit { copy(copy = CopyRules.togglePlace(copy, place)) }

    fun setPlatform(platformId: Int) = edit { copy(platformId = platformId.takeIf { it != this.platformId }) }

    fun setHours(text: String) = change { it.withHours(text) }

    fun setStartedOn(day: String?) = edit { copy(startedOn = day) }

    fun setFinishedOn(day: String?) = edit { copy(finishedOn = day) }

    fun setAllAchievements(on: Boolean) = edit { copy(allAchievements = on) }

    fun setNotes(text: String) =
        edit {
            // The server refuses other control characters, which pasted text can hold.
            val kept = text.filterNot { it.isISOControl() && it !in LINE_BREAKS_AND_TABS }
            copy(notes = kept.take(MAX_NOTES_LENGTH))
        }

    fun save() {
        val open = mutableState.value as? GameLogState.Open ?: return
        if (open.saving || open.isGameGone) return
        val problem = open.draft.problem(today())
        if (problem != null) {
            mutableState.value = open.copy(problem = problem, confirmingDiscard = false)
            return
        }
        if (open.draft.unconfirmed == null && open.draft.change() == null) {
            closeNow()
            return
        }
        mutableState.value = open.copy(problem = null, saving = true, confirmingDiscard = false)
        work = viewModelScope.launch { mutableState.value = send(open.game, open.draft) }
    }

    /**
     * Closes the editor, or with changes made asks whether to discard them. Nothing closes a save on its way.
     * [unfinished] says a field holds what only the page can see, such as half a date.
     */
    fun close(unfinished: Boolean = false) {
        when (val current = mutableState.value) {
            is GameLogState.Closed -> Unit
            is GameLogState.Opening, is GameLogState.Failed -> closeNow()
            is GameLogState.Open ->
                when {
                    current.saving -> Unit
                    current.confirmingDiscard -> keepEditing()
                    current.hasSomethingToLose(unfinished) ->
                        mutableState.value = current.copy(confirmingDiscard = true)
                    else -> closeNow()
                }
        }
    }

    fun keepEditing() {
        mutableState.update {
            if (it is GameLogState.Open) it.copy(confirmingDiscard = false, removesOnDiscard = false) else it
        }
    }

    fun discard() {
        val open = mutableState.value as? GameLogState.Open
        if (open?.removesOnDiscard == true) repository.removeFromCollection(open.game.id)
        closeNow()
    }

    /**
     * Takes the game out of the collection, which the library's own notice can take back. With changes made it asks
     * first, as [close] does.
     */
    fun remove(unfinished: Boolean = false) {
        val open = mutableState.value as? GameLogState.Open ?: return
        if (open.saving || open.isGameGone) return
        if (open.hasSomethingToLose(unfinished)) {
            mutableState.value = open.copy(confirmingDiscard = true, removesOnDiscard = true)
        } else {
            repository.removeFromCollection(open.game.id)
            closeNow()
        }
    }

    private fun GameLogState.Open.hasSomethingToLose(unfinished: Boolean): Boolean =
        unfinished || draft.isChanged || draft.unconfirmed != null

    /**
     * Sends what the player touched. After a save whose outcome is unknown the entry is read first, and nothing is
     * sent over a value another device wrote before the player has been told.
     */
    private suspend fun send(
        shown: LogGame,
        draft: GameLogDraft,
    ): GameLogState {
        if (draft.unconfirmed == null) return sendChange(shown, draft)
        return when (val read = logs.read(shown.id)) {
            is LogRead.Found ->
                if (draft.replacesUnseen(read.log)) {
                    GameLogState.Open(shown, draft.rebased(read.log), LogProblem.ChangedElsewhere)
                } else {
                    sendChange(shown, draft.rebased(read.log))
                }
            is LogRead.Failed -> GameLogState.Open(shown, draft, read.problem)
            LogRead.Gone -> gameGone(shown, draft)
            LogRead.Dropped -> closed()
        }
    }

    private suspend fun sendChange(
        shown: LogGame,
        draft: GameLogDraft,
    ): GameLogState {
        val change = draft.change() ?: return saved()
        return stateAfter(logs.save(shown.id, change, draft.saved.version), shown, draft)
    }

    private fun read(shown: LogGame) {
        mutableState.value = GameLogState.Opening(shown)
        work =
            viewModelScope.launch {
                mutableState.value =
                    when (val read = logs.read(shown.id)) {
                        is LogRead.Found -> GameLogState.Open(shown, GameLogDraft(read.log))
                        is LogRead.Failed -> GameLogState.Failed(shown, read.problem)
                        LogRead.Gone, LogRead.Dropped -> closed()
                    }
            }
    }

    private suspend fun stateAfter(
        result: LogSave,
        shown: LogGame,
        draft: GameLogDraft,
    ): GameLogState =
        when (result) {
            LogSave.Saved -> saved()
            LogSave.Dropped -> closed()
            is LogSave.Failed ->
                when (result.problem) {
                    // Unavailable too: the server's time limit and its own failures can answer after the write.
                    LogProblem.ChangedElsewhere, LogProblem.Network, LogProblem.Unavailable ->
                        stateOnEntry(result.problem, shown, draft)
                    else -> GameLogState.Open(shown, draft, result.problem)
                }
        }

    /**
     * After [problem] the entry is read again. It may hold the change already: the answer was lost, the server failed
     * after the write, or another device wrote the same. Otherwise it shows with what the player touched kept over it,
     * and says so when that would replace what another device wrote.
     */
    private suspend fun stateOnEntry(
        problem: LogProblem,
        shown: LogGame,
        draft: GameLogDraft,
    ): GameLogState =
        when (val read = logs.read(shown.id)) {
            is LogRead.Found ->
                if (draft.matches(read.log)) {
                    saved()
                } else {
                    val told = if (draft.replacesUnseen(read.log)) LogProblem.ChangedElsewhere else problem
                    GameLogState.Open(shown, draft.rebased(read.log), told)
                }
            is LogRead.Failed -> GameLogState.Open(shown, draft.copy(unconfirmed = draft.edited), problem)
            LogRead.Gone -> gameGone(shown, draft)
            LogRead.Dropped -> closed()
        }

    private fun gameGone(
        shown: LogGame,
        draft: GameLogDraft,
    ): GameLogState = GameLogState.Open(shown, draft, LogProblem.NotInCollection)

    private fun edit(change: GameLog.() -> GameLog) = change { it.edit(change) }

    private fun change(next: (GameLogDraft) -> GameLogDraft) {
        mutableState.update {
            if (it is GameLogState.Open && !it.saving && !it.isGameGone) {
                it.copy(draft = next(it.draft), problem = null, confirmingDiscard = false, removesOnDiscard = false)
            } else {
                it
            }
        }
    }

    private fun saved(): GameLogState {
        savedCount += 1
        return closed()
    }

    private fun closed(): GameLogState = GameLogState.Closed(savedCount)

    private fun closeNow() {
        work?.cancel()
        mutableState.value = closed()
    }

    private fun lineOf(
        account: AuthState,
        memory: LibraryMemory,
        shown: LogGame?,
    ): LogLine? {
        if (account.userId() == null || shown == null) return null
        val record = memory.games[shown.id] ?: return null
        if (record.standing !is GameStanding.InCollection) return null
        val verdict = LogVerdict.fromApiName(record.log?.rating)
        val hours = record.log?.hours?.let(GameLogDraft::hoursText)
        val platform = shown.platforms.firstOrNull { it.id == record.log?.platformId }?.name
        return LogLine(verdict, hours, platform.takeIf { verdict == null || hours == null })
    }

    private fun AuthState.userId(): String? = (this as? AuthState.SignedIn)?.userId

    private fun GameLogState.game(): LogGame? =
        when (this) {
            is GameLogState.Closed -> null
            is GameLogState.Opening -> game
            is GameLogState.Failed -> game
            is GameLogState.Open -> game
        }

    companion object {
        private const val LINE_BREAKS_AND_TABS = "\n\r\t"

        /** The most the server takes in the notes, counted as a text field counts. */
        const val MAX_NOTES_LENGTH = 2000
    }
}
