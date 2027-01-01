// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.library.AchievementWord
import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.EditionOption
import dev.vladleesi.braindanceapp.data.library.EditionRow
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.LogSummary
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val GAME = 7L

private val PC = Platform(6, "PC (Microsoft Windows)")
private val PLAYSTATION = Platform(167, "PlayStation 5")

private val SHOWN =
    LogGame(
        id = GAME,
        name = "Control",
        coverUrl = "https://images.example.test/cover.jpg",
        platforms = listOf(PC, PLAYSTATION),
        editions = listOf(EditionOption(11, "Ultimate Edition")),
        shownEdition = null,
        mainStoryHours = 12,
    )

private val SAVED =
    GameLog(version = 4, status = LibraryStatus.Playing, rating = "like", hours = 12.0, platformId = 6)

/** Answers the view model as a test scripts it, and keeps what it was asked to save. */
internal class ScriptedLogs : GameLogs {
    var stored = SAVED
    var reads = 0
    var readAnswer: (GameLog) -> LogRead = { LogRead.Found(it) }
    var saveAnswer: LogSave = LogSave.Saved
    var saveGate: CompletableDeferred<Unit>? = null
    val saves = mutableListOf<Triple<Long, LibraryEntryChange, Long>>()

    override suspend fun read(gameId: Long): LogRead {
        reads += 1
        return readAnswer(stored)
    }

    override suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        draft: GameLogDraft,
    ): LogSave {
        saves += Triple(gameId, change, draft.saved.version)
        saveGate?.await()
        return saveAnswer
    }
}

/** One field as the player changes it, and as another device then writes it. */
private class TwoWrites(
    val field: String,
    val typed: GameLogViewModel.() -> Unit,
    val theirs: GameLog.() -> GameLog,
)

private val twoWrites =
    listOf(
        TwoWrites("notes", { setNotes("mine") }) { copy(notes = "theirs") },
        TwoWrites("status", { setStatus(LibraryStatus.Completed) }) { copy(status = LibraryStatus.Dropped) },
        TwoWrites("rating", { setVerdict(LogVerdict.Loved) }) { copy(rating = "mixed") },
        TwoWrites("a cleared rating", { setVerdict(LogVerdict.Liked) }) { copy(rating = "mixed") },
        TwoWrites("a rating they cleared", { setVerdict(LogVerdict.Loved) }) { copy(rating = null) },
        TwoWrites("hours", { setHours("40") }) { copy(hours = 30.0) },
        TwoWrites("cleared hours", { setHours("") }) { copy(hours = 30.0) },
        TwoWrites("platform", { setPlatform(167) }) { copy(platformId = 48) },
        TwoWrites("a start date over their finish date", { setStartedOn("2026-01-01") }) {
            copy(finishedOn = "2025-01-01")
        },
        TwoWrites("copy", { chooseCopyKind(CopyKind.Physical) }) {
            copy(copy = OwnedCopy("borrowed", emptyList()))
        },
        TwoWrites("edition", { setEdition(11) }) { copy(editionId = 12) },
    )

/** A log opened over scripted answers, for the tests of the view model. */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class GameLogViewModelFixture : ViewModelTest() {
    protected val game = MutableStateFlow<LogGame?>(SHOWN)
    protected val logs = ScriptedLogs()
    protected val repository = FakeLibraryRepository()

    protected val playing = GameStanding.InCollection(LibraryStatus.Playing)

    protected fun holds(
        standing: GameStanding = playing,
        log: LogSummary? = LogSummary("love", 42.0, 167),
    ) = repository.setGames(mapOf(GAME to GameRecord(standing, emptySet(), log)))

    protected fun test(block: suspend TestScope.(GameLogViewModel) -> Unit) =
        runTest(dispatcher) {
            val viewModel = GameLogViewModel(game, logs, repository) { LocalDate(2026, 12, 30) }
            holds()
            advanceUntilIdle()
            block(viewModel)
        }

    protected suspend fun TestScope.opened(viewModel: GameLogViewModel): GameLogState.Open {
        viewModel.open()
        advanceUntilIdle()
        return viewModel.current()
    }

    protected fun GameLogViewModel.current(): GameLogState.Open = assertIs(state.value)

    protected fun GameLogViewModel.edited() = current().draft.edited
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class GameLogViewModelTest : GameLogViewModelFixture() {
    @Test
    fun theLineSaysTheFirstTwoThingsFilledIn() =
        test { viewModel ->
            assertEquals(LogLine(verdict = LogVerdict.Loved, hours = "42"), viewModel.line.value)

            holds(log = LogSummary(null, 42.5, 167))
            advanceUntilIdle()
            assertEquals(LogLine(hours = "42.5", platform = "PlayStation 5"), viewModel.line.value)

            holds(log = LogSummary("mixed", null, 6))
            advanceUntilIdle()
            assertEquals(LogLine(verdict = LogVerdict.Mixed, platform = PC.name), viewModel.line.value)

            holds(log = null)
            advanceUntilIdle()
            assertEquals(LogLine(), viewModel.line.value)
        }

    @Test
    fun onlyAGameInTheCollectionHasALine() =
        test { viewModel ->
            holds(standing = GameStanding.OnWishlist)
            advanceUntilIdle()
            assertNull(viewModel.line.value)

            holds()
            game.value = null
            advanceUntilIdle()
            assertNull(viewModel.line.value)

            viewModel.open()
            advanceUntilIdle()
            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertEquals(0, logs.reads)
        }

    @Test
    fun openingReadsTheEntryOnce() =
        test { viewModel ->
            viewModel.open()
            assertIs<GameLogState.Opening>(viewModel.state.value)
            viewModel.open()
            advanceUntilIdle()

            assertEquals(SAVED, viewModel.current().draft.saved)
            assertEquals(1, logs.reads)
        }

    @Test
    fun aFailedReadOffersToTryAgain() =
        test { viewModel ->
            logs.readAnswer = { LogRead.Failed(LogProblem.Network) }
            viewModel.open()
            advanceUntilIdle()
            assertEquals(GameLogState.Failed(SHOWN, LogProblem.Network), viewModel.state.value)

            logs.readAnswer = { LogRead.Found(it) }
            viewModel.retry()
            advanceUntilIdle()

            assertIs<GameLogState.Open>(viewModel.state.value)
        }

    @Test
    fun theSameAnswerAgainClearsAVerdictAndAPlatform() =
        test { viewModel ->
            opened(viewModel)

            viewModel.setVerdict(LogVerdict.Liked)
            viewModel.setPlatform(6)

            assertNull(viewModel.edited().rating)
            assertNull(viewModel.edited().platformId)

            viewModel.setVerdict(LogVerdict.Loved)
            viewModel.setPlatform(167)

            assertEquals("love", viewModel.edited().rating)
            assertEquals(167, viewModel.edited().platformId)
        }

    @Test
    fun theWordForTheTopAwardFollowsPlayedOnAndItsValueStays() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setAllAchievements(true)
            assertEquals(AchievementWord.AllAchievements, viewModel.current().achievements)

            viewModel.setPlatform(167)

            assertEquals(AchievementWord.Platinum, viewModel.current().achievements)
            assertEquals(true, viewModel.edited().allAchievements)
        }

    @Test
    fun theCopyAndTheEditionFollowTheirRules() =
        test { viewModel ->
            opened(viewModel)

            viewModel.togglePlace(CopyPlace.Steam)
            assertEquals(OwnedCopy("digital", listOf("steam")), viewModel.edited().copy)

            viewModel.chooseCopyKind(CopyKind.Physical)
            assertEquals(emptyList(), viewModel.current().places)

            viewModel.setEdition(11)
            val row = assertIs<EditionRow.Choice>(viewModel.current().edition)
            assertEquals(11L, row.chosen)
        }

    @Test
    fun aSaveSendsTheTouchedFieldsAndClosesWithOneNotice() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            viewModel.setStatus(LibraryStatus.Completed)
            viewModel.setHours("20,5")
            viewModel.setNotes("Good")

            viewModel.save()
            viewModel.save()
            advanceUntilIdle()

            val (gameId, change, version) = logs.saves.single()
            assertEquals(GAME, gameId)
            assertEquals(4L, version)
            assertEquals(JsonPrimitive("love"), change.rating)
            assertEquals(JsonPrimitive(20.5), change.hours)
            assertEquals(JsonPrimitive("Good"), change.notes)
            assertEquals(JsonPrimitive("completed"), change.status)
            assertNull(change.platformId)
            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun aChosenEditionIsTheOnlyFieldSent() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setEdition(11)

            viewModel.save()
            advanceUntilIdle()

            val (gameId, change, _) = logs.saves.single()
            assertEquals(GAME, gameId)
            assertEquals(JsonPrimitive(11L), change.editionId)
            assertNull(change.status)
            assertNull(change.allAchievements)
        }

    @Test
    fun anEditionNoLongerListedSurvivesAnotherChange() =
        test { viewModel ->
            logs.stored = SAVED.copy(editionId = 99)
            opened(viewModel)
            assertEquals(99L, assertIs<EditionRow.Choice>(viewModel.current().edition).unlisted)

            viewModel.setVerdict(LogVerdict.Loved)
            viewModel.save()
            advanceUntilIdle()

            assertNull(
                logs.saves
                    .single()
                    .second.editionId,
            )
        }

    @Test
    fun theNotesStopAtTheServersLimit() =
        test { viewModel ->
            opened(viewModel)

            viewModel.setNotes("a".repeat(2001))

            assertEquals(2000, viewModel.edited().notes.length)
        }

    @Test
    fun aSaveWithNothingTouchedSendsNothing() =
        test { viewModel ->
            opened(viewModel)

            viewModel.save()
            advanceUntilIdle()

            assertEquals(emptyList(), logs.saves)
            assertEquals(GameLogState.Closed(savedCount = 0), viewModel.state.value)
        }

    @Test
    fun aWrongDateOrHoursStopTheSaveWithNoRequest() =
        test { viewModel ->
            opened(viewModel)

            viewModel.setStartedOn("2026-12-10")
            viewModel.setFinishedOn("2026-12-09")
            viewModel.save()
            assertEquals(LogProblem.FinishBeforeStart, viewModel.current().problem)

            viewModel.setFinishedOn(null)
            assertNull(viewModel.current().problem)
            viewModel.setHours("a lot")
            viewModel.save()
            assertEquals(LogProblem.Hours, viewModel.current().problem)
            advanceUntilIdle()

            assertEquals(emptyList(), logs.saves)
        }

    @Test
    fun nothingChangesWhileASaveIsOnItsWay() =
        test { viewModel ->
            logs.saveGate = CompletableDeferred()
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            viewModel.save()
            runCurrent()

            viewModel.setNotes("Too late")
            viewModel.close()
            viewModel.remove()

            assertEquals(true, viewModel.current().saving)
            assertEquals("", viewModel.edited().notes)
            logs.saveGate?.complete(Unit)
            advanceUntilIdle()
            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertEquals(emptyList(), repository.calls.filter { it.startsWith("remove") })
        }

    @Test
    fun aChangeElsewhereShowsTheServersValuesAndKeepsWhatWasTyped() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            logs.saveAnswer = LogSave.Failed(LogProblem.ChangedElsewhere)
            logs.stored = SAVED.copy(version = 5, hours = 30.0)

            viewModel.save()
            advanceUntilIdle()

            val open = viewModel.current()
            assertEquals(LogProblem.ChangedElsewhere, open.problem)
            assertEquals("love", open.draft.edited.rating)
            assertEquals("30", open.draft.hoursText)
            assertEquals(5L, open.draft.saved.version)
        }

    @Test
    fun closingAChangedLogAsksFirst() =
        test { viewModel ->
            opened(viewModel)
            viewModel.close()
            assertIs<GameLogState.Closed>(viewModel.state.value)

            opened(viewModel)
            viewModel.setNotes("Draft")
            viewModel.close()
            assertEquals(true, viewModel.current().confirmingDiscard)
            viewModel.close()
            assertEquals(false, viewModel.current().confirmingDiscard)
            viewModel.close()
            viewModel.discard()

            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertEquals(emptyList(), logs.saves)
        }

    @Test
    fun theLogClosesWhenTheSessionEndsOrTheAccountChanges() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("Mine")
            repository.endSession()
            advanceUntilIdle()
            assertIs<GameLogState.Closed>(viewModel.state.value)

            repository.signIn("ann")
            holds()
            advanceUntilIdle()
            opened(viewModel)
            repository.signIn("bob")
            advanceUntilIdle()

            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertNull(viewModel.line.value)
        }

    @Test
    fun aPageThatShowsAnotherReleaseClosesTheLog() =
        test { viewModel ->
            opened(viewModel)

            game.value = SHOWN.copy(id = 11)
            advanceUntilIdle()

            assertIs<GameLogState.Closed>(viewModel.state.value)
        }

    @Test
    fun removingClosesTheLogAndTakesTheGameOut() =
        test { viewModel ->
            opened(viewModel)

            viewModel.remove()
            advanceUntilIdle()

            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertEquals("removeFromCollection 7", repository.calls.last())
            assertNull(viewModel.line.value)
        }

    @Test
    fun aGameGoneElsewhereClosesTheLog() =
        test { viewModel ->
            logs.readAnswer = { LogRead.Gone }
            viewModel.open()
            advanceUntilIdle()

            assertIs<GameLogState.Closed>(viewModel.state.value)
        }

    @Test
    fun removingWithChangesAsksFirst() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("Draft")

            viewModel.remove()

            assertEquals(true, viewModel.current().confirmingDiscard)
            assertEquals(emptyList(), repository.calls.filter { it.startsWith("remove") })
            viewModel.discard()
            advanceUntilIdle()
            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertEquals("removeFromCollection 7", repository.calls.last())
        }

    @Test
    fun keepingTheChangesForgetsTheRemovalAsked() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("Draft")
            viewModel.remove()

            viewModel.keepEditing()
            viewModel.close()
            viewModel.discard()
            advanceUntilIdle()

            assertEquals(emptyList(), repository.calls.filter { it.startsWith("remove") })
        }

    @Test
    fun aHalfTypedDateIsAChangeThatClosingAsksAbout() =
        test { viewModel ->
            opened(viewModel)

            viewModel.close(unfinished = true)

            assertEquals(true, viewModel.current().confirmingDiscard)
            viewModel.keepEditing()
            viewModel.remove(unfinished = true)
            assertEquals(true, viewModel.current().confirmingDiscard)
            assertEquals(emptyList(), repository.calls.filter { it.startsWith("remove") })
        }

    @Test
    fun controlCharactersAreTakenOutOfTheNotes() =
        test { viewModel ->
            opened(viewModel)

            viewModel.setNotes("a\u0000b\u0007c\td\ne\r\n\u007ff\u0085g\u001bh")

            assertEquals("abc\td\ne\r\nfgh", viewModel.edited().notes)
            viewModel.setNotes("\u0000".repeat(3) + "a".repeat(2001))
            assertEquals("a".repeat(2000), viewModel.edited().notes)
        }

    @Test
    fun aSignedOutPlayerHasNoLog() =
        test { viewModel ->
            repository.endSession(AuthState.SignedOut)
            advanceUntilIdle()
            viewModel.open()
            advanceUntilIdle()

            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertNull(viewModel.line.value)
        }
}

/** What the log does with a save that failed, when the server may hold it all the same or may not. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class GameLogUnclearSaveTest : GameLogViewModelFixture() {
    @Test
    fun aLostAnswerThatArrivedCountsAsSaved() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            logs.saveAnswer = LogSave.Failed(LogProblem.Network)
            logs.stored = SAVED.copy(version = 5, rating = "love")

            viewModel.save()
            advanceUntilIdle()

            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
            assertEquals(2, logs.reads)
        }

    @Test
    fun aRefusedVersionOfAnEntryThatHoldsTheChangeCountsAsSaved() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            // Another device wrote the same, so the version has moved and there is nothing left to send.
            logs.saveAnswer = LogSave.Failed(LogProblem.ChangedElsewhere)
            logs.stored = SAVED.copy(version = 5, rating = "love")

            viewModel.save()
            advanceUntilIdle()

            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun aLostAnswerThatDidNotArriveLosesNothing() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            logs.saveAnswer = LogSave.Failed(LogProblem.Network)

            viewModel.save()
            advanceUntilIdle()

            assertEquals(LogProblem.Network, viewModel.current().problem)
            assertEquals("love", viewModel.edited().rating)
        }

    @Test
    fun aNoteSavedByARequestThatThenFailedIsClearedByTheNextSave() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("secret")
            // The server's time limit answers Unavailable, also after the write.
            logs.saveAnswer = LogSave.Failed(LogProblem.Unavailable)
            logs.stored = SAVED.copy(version = 5, notes = "secret")

            viewModel.save()
            advanceUntilIdle()

            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun anUnavailableSaveThatDidNotArriveKeepsTheDraft() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            logs.saveAnswer = LogSave.Failed(LogProblem.Unavailable)

            viewModel.save()
            advanceUntilIdle()

            assertEquals(LogProblem.Unavailable, viewModel.current().problem)
            assertEquals("love", viewModel.edited().rating)
            assertEquals(2, logs.reads)
        }

    @Test
    fun aRefusalKeepsTheDraftAndAsksForNothingMore() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setVerdict(LogVerdict.Loved)
            for (problem in listOf(LogProblem.TooManyRequests, LogProblem.Refused)) {
                logs.saveAnswer = LogSave.Failed(problem)

                viewModel.save()
                advanceUntilIdle()

                assertEquals(problem, viewModel.current().problem)
                assertEquals("love", viewModel.edited().rating)
            }
            assertEquals(1, logs.reads)
        }

    /** A save whose answer is lost, and whose check gets no answer either. The server holds [committed] after it. */
    private suspend fun TestScope.saveAndLoseEveryAnswer(
        viewModel: GameLogViewModel,
        committed: GameLog,
    ) {
        logs.saveAnswer = LogSave.Failed(LogProblem.Network)
        logs.readAnswer = { LogRead.Failed(LogProblem.Network) }
        logs.stored = committed
        viewModel.save()
        advanceUntilIdle()
        logs.saveAnswer = LogSave.Saved
        logs.readAnswer = { LogRead.Found(it) }
    }

    @Test
    fun aNoteClearedAfterALostSaveIsClearedOnTheServer() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("secret")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED.copy(version = 5, notes = "secret"))
            assertEquals(LogProblem.Network, viewModel.current().problem)

            viewModel.setNotes("")
            viewModel.save()
            advanceUntilIdle()

            val (_, change, version) = logs.saves.last()
            assertEquals(JsonNull, change.notes)
            assertEquals(5L, version)
            assertEquals(2, logs.saves.size)
            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun aNoteClearedAfterALostSaveThatNeverArrivedHasNothingToSend() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("secret")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED)
            val reads = logs.reads

            viewModel.setNotes("")
            viewModel.save()
            advanceUntilIdle()

            assertEquals(reads + 1, logs.reads, "what the server holds is learned first")
            assertEquals(1, logs.saves.size)
            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun aSpaceTypedInEmptyNotesErasesNoOtherDevicesNote() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setHours("24")
            viewModel.setNotes(" ")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED.copy(version = 5, notes = "theirs"))

            viewModel.save()
            advanceUntilIdle()

            val (_, change, _) = logs.saves.last()
            assertNull(change.notes)
            assertEquals(JsonPrimitive(24.0), change.hours)
        }

    @Test
    fun aSaveThatIsStillUnclearSendsNothingMore() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("secret")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED.copy(version = 5, notes = "secret"))
            logs.readAnswer = { LogRead.Failed(LogProblem.Network) }

            viewModel.setNotes("")
            viewModel.save()
            advanceUntilIdle()

            assertEquals(LogProblem.Network, viewModel.current().problem)
            assertEquals(1, logs.saves.size)
        }

    @Test
    fun closingAfterAnUnclearSaveAsksEvenWhenTheFieldsLookUnchanged() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("secret")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED.copy(version = 5, notes = "secret"))
            viewModel.setNotes("")

            viewModel.close()

            assertEquals(true, viewModel.current().confirmingDiscard)
            assertEquals(true, viewModel.current().isSaveUnknown)
        }

    @Test
    fun aSaveAfterALostOneSendsNothingOverWhatAnotherDeviceWrote() =
        test { viewModel ->
            for (case in twoWrites) {
                logs.stored = SAVED
                logs.saves.clear()
                opened(viewModel)
                case.typed(viewModel)
                saveAndLoseEveryAnswer(viewModel, committed = SAVED)
                val typed = viewModel.edited()
                logs.stored = case.theirs(SAVED).copy(version = 5)

                viewModel.save()
                advanceUntilIdle()

                assertEquals(1, logs.saves.size, "${case.field}: nothing more is sent")
                assertEquals(LogProblem.ChangedElsewhere, viewModel.current().problem, case.field)
                assertEquals(
                    5L,
                    viewModel
                        .current()
                        .draft.saved.version,
                    case.field,
                )
                assertEquals(typed.notes, viewModel.edited().notes, case.field)

                viewModel.save()
                advanceUntilIdle()

                assertEquals(2, logs.saves.size, "${case.field}: the next Save sends")
                assertEquals(5L, logs.saves.last().third, case.field)
                assertIs<GameLogState.Closed>(viewModel.state.value, case.field)
            }
        }

    @Test
    fun aCheckThatFindsAnotherDevicesValueSaysSoAndOnlyTheNextSaveSendsOverIt() =
        test { viewModel ->
            for (case in twoWrites) {
                logs.stored = SAVED
                logs.saves.clear()
                opened(viewModel)
                case.typed(viewModel)
                // The save never arrives, and by the time of the check another device has written.
                logs.saveAnswer = LogSave.Failed(LogProblem.Network)
                logs.stored = case.theirs(SAVED).copy(version = 5)

                viewModel.save()
                advanceUntilIdle()

                assertEquals(LogProblem.ChangedElsewhere, viewModel.current().problem, case.field)
                assertEquals(1, logs.saves.size, case.field)
                logs.saveAnswer = LogSave.Saved
                viewModel.save()
                advanceUntilIdle()
                assertEquals(5L, logs.saves.last().third, case.field)
                assertIs<GameLogState.Closed>(viewModel.state.value, case.field)
            }
        }

    @Test
    fun whatTheLostSaveItselfWroteIsNoOtherDevicesValue() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("first")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED.copy(version = 5, notes = "first"))
            viewModel.setNotes("second")

            viewModel.save()
            advanceUntilIdle()

            assertEquals(
                JsonPrimitive("second"),
                logs.saves
                    .last()
                    .second.notes,
            )
            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun anotherDevicesChangeOfAFieldThePlayerLeftAloneStopsNothing() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("mine")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED)
            logs.stored = SAVED.copy(version = 5, hours = 30.0)

            viewModel.save()
            advanceUntilIdle()

            assertEquals(5L, logs.saves.last().third)
            assertNull(
                logs.saves
                    .last()
                    .second.hours,
            )
            assertEquals(GameLogState.Closed(savedCount = 1), viewModel.state.value)
        }

    @Test
    fun aGameRemovedElsewhereKeepsWhatWasTyped() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("Mine")
            logs.saveAnswer = LogSave.Failed(LogProblem.ChangedElsewhere)
            logs.readAnswer = { LogRead.Gone }

            viewModel.save()
            advanceUntilIdle()

            assertEquals(LogProblem.NotInCollection, viewModel.current().problem)
            assertEquals("Mine", viewModel.edited().notes)

            viewModel.setNotes("")
            viewModel.save()
            viewModel.remove()
            advanceUntilIdle()

            assertEquals("Mine", viewModel.edited().notes)
            assertEquals(1, logs.saves.size)
            assertEquals(emptyList(), repository.calls.filter { it.startsWith("remove") })
            viewModel.close()
            assertEquals(true, viewModel.current().confirmingDiscard)
            viewModel.discard()
            assertIs<GameLogState.Closed>(viewModel.state.value)
        }

    @Test
    fun aGameFoundRemovedAfterAnUnclearSaveKeepsWhatWasTyped() =
        test { viewModel ->
            opened(viewModel)
            viewModel.setNotes("Mine")
            saveAndLoseEveryAnswer(viewModel, committed = SAVED)
            logs.readAnswer = { LogRead.Gone }

            viewModel.save()
            advanceUntilIdle()

            assertEquals(LogProblem.NotInCollection, viewModel.current().problem)
            assertEquals("Mine", viewModel.edited().notes)
        }
}
