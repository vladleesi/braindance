// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.ui.library.GameLogState
import dev.vladleesi.braindanceapp.ui.library.GameLogViewModel
import dev.vladleesi.braindanceapp.ui.library.LogGame
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A save against a newer value the device already holds: the player is told and nothing is saved over it, while what
 * the device has not heard of yet, another field and the player's own earlier save do not stand in the way.
 */
class LogConflictsTest {
    /** The editor as it opens now, with what the player then changes. */
    private suspend fun Harness.editing(
        gameId: Long,
        change: GameLog.() -> GameLog,
    ): GameLogDraft = GameLogDraft(log(gameId)).edit(change)

    private suspend fun Harness.save(
        gameId: Long,
        draft: GameLogDraft,
    ): LogSave = logs.save(gameId, assertNotNull(draft.change()), draft)

    /** What another device saves, brought by a sync. */
    private suspend fun Harness.sync(
        gameId: Long,
        fields: Map<String, JsonElement>,
        status: String = "playing",
    ) {
        backend.serverSetStatus(gameId, status, fields)
        pass(1.minutes)
        repository.refreshNow()
        pass(3.seconds)
    }

    /** A change of the hours that the server puts off, so it still waits when a later pull arrives. */
    private suspend fun Harness.changeOfTheHoursThatWaits(gameId: Long) {
        backend.outcome = { "deferred" to null }
        save(gameId, LibraryEntryChange(hours = JsonPrimitive(12.0)))
        pass(1.minutes)
    }

    /** A game with the note "A", read by the device and online. */
    private suspend fun Harness.playingWithANote(gameId: Long) {
        backend.serverSetStatus(gameId, "playing", mapOf("notes" to text("A")))
        signInAndSync()
        repository.readGame(gameId)
    }

    @Test
    fun aFieldThatChangedOnThePhoneWhileTheEditorWasOpenIsNotSavedOver() =
        harnessTest { harness ->
            harness.playingWithANote(5)
            val draft = harness.editing(5) { copy(notes = "B") }
            harness.sync(5, mapOf("notes" to text("C")))

            assertEquals(LogSave.Failed(LogProblem.ChangedElsewhere), harness.save(5, draft))

            assertEquals("C", harness.log(5).notes)
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aNewerValuePulledWhileAnotherChangeWaitsIsNotSavedOver() {
        listOf("notes", "status").forEach { written ->
            harnessTest { harness ->
                harness.playingWithANote(5)
                harness.changeOfTheHoursThatWaits(5)
                val draft =
                    harness.editing(5) {
                        if (written == "notes") copy(notes = "B") else copy(status = LibraryStatus.Completed)
                    }
                val elsewhere = if (written == "notes") "playing" else "paused"
                harness.sync(5, mapOf("notes" to text(if (written == "notes") "C" else "A")), elsewhere)

                assertEquals(LogSave.Failed(LogProblem.ChangedElsewhere), harness.save(5, draft), written)
                val shown = harness.log(5)
                assertEquals(if (written == "notes") "C" else "A", shown.notes, written)
                assertEquals(elsewhere, shown.status?.apiName, written)
                assertEquals(12.0, shown.hours, written)

                // The editor goes on from what it has just read, so the next Save is not refused again.
                assertEquals(LogSave.Saved, harness.save(5, draft.rebased(shown)), written)
                harness.backend.outcome = { null }
                syncNow(harness)
                assertEquals(if (written == "notes") "B" else "A", harness.serverField(5, "notes"), written)
                assertEquals(if (written == "notes") "playing" else "completed", harness.backend.statusOf(5))
                assertEquals("12.0", harness.serverField(5, "hours"), written)
            }
        }
    }

    @Test
    fun thePlayersOwnSaveThatWaitsIsNotTakenForAnotherDevices() =
        harnessTest { harness ->
            harness.playingWithANote(5)
            harness.backend.outcome = { "deferred" to null }
            harness.save(5, harness.editing(5) { copy(notes = "B") })
            harness.sync(5, mapOf("rating" to text("loved")))
            val shown = harness.log(5)
            assertEquals("B" to "loved", shown.notes to shown.rating)

            assertEquals(LogSave.Saved, harness.save(5, harness.editing(5) { copy(notes = "C") }))

            harness.backend.outcome = { null }
            syncNow(harness)
            assertEquals("C", harness.serverField(5, "notes"))
        }

    @Test
    fun aChangeTheSaveDoesNotReplaceLetsItThrough() {
        // Another field, and the field being changed set to the same value.
        listOf("rating" to "loved", "notes" to "B").forEach { (field, value) ->
            harnessTest { harness ->
                harness.playingWithANote(5)
                val draft = harness.editing(5) { copy(notes = "B") }
                harness.sync(5, mapOf(field to text(value)))

                assertEquals(LogSave.Saved, harness.save(5, draft), field)

                syncNow(harness)
                assertEquals("B", harness.serverField(5, "notes"), field)
                assertEquals(value, harness.serverField(5, field), field)
            }
        }
    }

    @Test
    fun thePlayersOwnEarlierSaveAndTheSyncThatConfirmsItDoNotStandInTheWay() =
        harnessTest { harness ->
            harness.playingWithANote(5)
            harness.goOffline()
            harness.pass(3.seconds)
            assertEquals(LogSave.Saved, harness.save(5, harness.editing(5) { copy(notes = "B", hours = 12.0) }))
            val draft = harness.editing(5) { copy(notes = "C", hours = 13.0) }
            syncNow(harness)

            assertEquals(LogSave.Saved, harness.save(5, draft))

            assertEquals("C", harness.log(5).notes)
        }

    @Test
    fun aChangeThePhoneDoesNotKnowOfYetLosesToTheLaterSave() =
        harnessTest { harness ->
            harness.playingWithANote(5)
            val draft = harness.editing(5) { copy(notes = "B") }
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("C")))
            harness.pass(1.seconds)

            assertEquals(LogSave.Saved, harness.save(5, draft))

            syncNow(harness)
            assertEquals("B", harness.serverField(5, "notes"))
        }

    @Test
    fun theEditorShowsTheNewerNoteAndKeepsWhatWasTyped() = theEditorShowsTheNewerNote(anotherChangeWaits = false)

    @Test
    fun theEditorShowsANewerNotePulledWhileAnotherChangeWaits() = theEditorShowsTheNewerNote(anotherChangeWaits = true)

    private fun theEditorShowsTheNewerNote(anotherChangeWaits: Boolean) =
        journeyTest { harness ->
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("A")))
            harness.signedInAndSynced()
            harness.repository.readGame(5)
            if (anotherChangeWaits) harness.changeOfTheHoursThatWaits(5)
            val game = LogGame(5, "Game", "", emptyList(), emptyList(), null, null)
            val viewModel = GameLogViewModel(MutableStateFlow(game), harness.logs, harness.repository)
            harness.pass(1.seconds)
            viewModel.open()
            harness.pass(1.seconds)
            viewModel.setNotes("B")
            harness.sync(5, mapOf("notes" to text("C")))

            viewModel.save()
            harness.pass(1.seconds)

            val open = assertIs<GameLogState.Open>(viewModel.state.value)
            assertEquals(LogProblem.ChangedElsewhere, open.problem)
            assertEquals("C" to "B", open.draft.saved.notes to open.draft.edited.notes)

            viewModel.save()
            harness.pass(1.seconds)
            assertIs<GameLogState.Closed>(viewModel.state.value)
            assertEquals("B", harness.log(5).notes)
            viewModel.viewModelScope.cancel()
        }
}
