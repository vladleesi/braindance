// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GAME = 7L
private const val OTHER_GAME = 8L

/**
 * [FakeLibraryRepository] answers like [RemoteLibraryRepository] on what screens lean on (pitfall 8): every case runs
 * against both, so a fake that drifts, such as one whose new list is not in the overview yet, fails here and not as a
 * screen test that locks in the quirk.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeLibraryRepositoryConformanceTest : ViewModelTest() {
    /** One repository under test, signed in as `ann` when it is built, with the overview read. */
    private abstract class Subject {
        abstract val repository: LibraryRepository

        /** Ends the session as the session manager does, without letting any coroutine run. */
        abstract fun endSession()

        abstract suspend fun TestScope.prepare()

        abstract fun close()
    }

    private inner class RemoteSubject : Subject() {
        private val backend = FakeLibraryBackend(dispatcher)
        private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
        private val scope = CoroutineScope(dispatcher + Job())
        private val remote =
            RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)
        override val repository: LibraryRepository = remote

        override fun endSession() {
            remote.sessionEnded()
            session.value = AuthState.SignedOut
        }

        override suspend fun TestScope.prepare() {
            remote.refreshSummary()
            advanceUntilIdle()
        }

        override fun close() {
            remote.close()
            scope.coroutineContext[Job]?.cancel()
        }
    }

    private class FakeSubject : Subject() {
        private val fake = FakeLibraryRepository()
        override val repository: LibraryRepository = fake

        override fun endSession() = fake.endSession()

        override suspend fun TestScope.prepare() = Unit

        override fun close() = Unit
    }

    private fun eachSubject(case: suspend TestScope.(Subject) -> Unit) {
        for (build in listOf<() -> Subject>({ RemoteSubject() }, { FakeSubject() })) {
            val subject = build()
            runTest(dispatcher) {
                try {
                    with(subject) { prepare() }
                    case(subject)
                } finally {
                    subject.close()
                }
            }
        }
    }

    private suspend fun TestScope.known(
        subject: Subject,
        gameId: Long = GAME,
    ) {
        subject.repository.readGame(gameId)
        advanceUntilIdle()
    }

    private fun LibraryRepository.listIds() =
        memory.value.summary
            ?.lists
            ?.map { it.id }
            .orEmpty()

    @Test
    fun aListMadeWhileSignedInIsInTheOverviewAtOnce() =
        eachSubject { subject ->
            val id = subject.repository.createList("Co-op", null)
            assertTrue(id in subject.repository.listIds(), "no advance: the id is already in the overview")
            assertNull(subject.repository.notice.value, "making a list posts nothing")
        }

    @Test
    fun aListMadeWhileSignedOutIsNotInTheOverviewAndPostsNothing() =
        eachSubject { subject ->
            subject.endSession()
            val id = subject.repository.createList("Co-op", null)
            assertFalse(id in subject.repository.listIds())
            assertNull(subject.repository.notice.value)
        }

    @Test
    fun aChangeToAListThatIsNotThereChangesAndPostsNothing() =
        eachSubject { subject ->
            known(subject)
            val before = subject.repository.memory.value.games[GAME]
            subject.repository.setOnList("00000000-0000-4000-8000-0000000000aa", GAME, true)
            subject.repository.deleteList("00000000-0000-4000-8000-0000000000aa")
            subject.repository.editList("00000000-0000-4000-8000-0000000000aa", "Renamed", null)
            advanceUntilIdle()
            assertNull(subject.repository.notice.value)
            assertEquals(before, subject.repository.memory.value.games[GAME])
            assertEquals(emptyList(), subject.repository.listIds())
        }

    @Test
    fun deletingAListPostsItsNameWithNoUndo() =
        eachSubject { subject ->
            val id = subject.repository.createList("Co-op", null)
            subject.repository.deleteList(id)
            val notice = assertNotNull(subject.repository.notice.value)
            assertEquals(LibraryNoticeContent.ListDeleted("Co-op"), notice.content)
            assertFalse(notice.canUndo)
            assertFalse(id in subject.repository.listIds())
        }

    @Test
    fun aNewerNoticeReplacesTheOlderAndOnlyTheLatestCanBeUndoneOrDismissed() =
        eachSubject { subject ->
            known(subject)
            known(subject, OTHER_GAME)
            val repository = subject.repository
            repository.setStatus(GAME, LibraryStatus.Playing)
            val first = assertNotNull(repository.notice.value)
            repository.setStatus(OTHER_GAME, LibraryStatus.Backlog)
            val second = assertNotNull(repository.notice.value)
            assertTrue(second.id > first.id, "notice ids grow")
            assertEquals(LibraryNoticeContent.AddedToStatus(LibraryStatus.Backlog), second.content)

            repository.undo(first.id)
            repository.dismiss(first.id)
            assertEquals(second, repository.notice.value, "a stale undo or dismiss does nothing")
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                repository.memory.value.games[GAME]
                    ?.standing,
            )

            repository.undo(second.id)
            advanceUntilIdle()
            assertNull(repository.notice.value)
            assertEquals(
                GameStanding.NotInLibrary,
                repository.memory.value.games[OTHER_GAME]
                    ?.standing,
            )
        }

    @Test
    fun theEndOfASessionWipesTheMemoryAndTheNoticeAtOnce() =
        eachSubject { subject ->
            known(subject)
            subject.repository.createList("Co-op", null)
            subject.repository.setStatus(GAME, LibraryStatus.Playing)
            assertNotNull(subject.repository.notice.value)

            subject.endSession()

            assertNull(subject.repository.notice.value, "no advance: nothing of the account is left")
            assertNull(subject.repository.memory.value.summary)
            assertEquals(emptyMap(), subject.repository.memory.value.games)
            assertTrue(subject.repository is SessionEndListener)
        }
}
