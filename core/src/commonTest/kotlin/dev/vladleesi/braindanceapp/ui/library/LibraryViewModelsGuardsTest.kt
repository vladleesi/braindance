// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val GAME = 7L
private const val OTHER_GAME = 8L
private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val PHANTOM = "00000000-0000-4000-8000-0000000000aa"

/**
 * The library view models' guards against ids that are only promises and sessions that end under them, over the real
 * repository, with a recording wrapper that can lie about an id (C3-1 to C3-3, and the picker, game and search fixes
 * the C3 probes found).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelsGuardsTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    private val scope = CoroutineScope(dispatcher + Job())
    private val real =
        RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)
    private val rec = Recording(real)

    /** The repository, recording what the view models send, and able to return an id it never added. */
    private class Recording(
        private val real: RemoteLibraryRepository,
    ) : LibraryRepository by real,
        OfflineLibrary {
        var phantomId: String? = null
        val createdLists = mutableListOf<String>()
        val setOnList = mutableListOf<Triple<String, Long, Boolean>>()
        val edits = mutableListOf<String>()

        /** The name and description of each edit, as the form cleaned them. */
        val edited = mutableListOf<Pair<String, String?>>()
        val publicChoices = mutableListOf<Boolean>()
        val deletes = mutableListOf<String>()
        val shelves = mutableListOf<ShelfRequest>()
        val gameGates = mutableMapOf<Long, CompletableDeferred<Unit>>()
        val gameAnswers = mutableMapOf<Long, LibraryRead<GameRecord>>()
        val gameReads = mutableListOf<Long>()
        val cancelledReads = mutableListOf<Long>()

        override fun createList(
            name: String,
            description: String?,
            isPublic: Boolean,
        ): String {
            createdLists += name
            return phantomId ?: real.createList(name, description, isPublic)
        }

        override fun setOnList(
            listId: String,
            gameId: Long,
            onList: Boolean,
        ) {
            setOnList += Triple(listId, gameId, onList)
            real.setOnList(listId, gameId, onList)
        }

        override fun editList(
            listId: String,
            name: String,
            description: String?,
        ) {
            edits += listId
            edited += name to description
        }

        override fun setListPublic(
            listId: String,
            isPublic: Boolean,
        ) {
            publicChoices += isPublic
        }

        override fun deleteList(listId: String) {
            deletes += listId
            real.deleteList(listId)
        }

        override suspend fun shelf(request: ShelfRequest): LibraryRead<LibraryPage<ShelfEntry>> {
            shelves += request
            return real.shelf(request)
        }

        override suspend fun readGame(gameId: Long): LibraryRead<GameRecord> {
            gameReads += gameId
            try {
                gameGates[gameId]?.await()
            } catch (error: CancellationException) {
                cancelledReads += gameId
                throw error
            }
            return gameAnswers[gameId] ?: real.readGame(gameId)
        }
    }

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                real.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    private suspend fun TestScope.listsPage(): LibraryViewModel {
        val library = LibraryViewModel(LibrarySection.Lists, rec)
        library.load()
        advanceUntilIdle()
        return library
    }

    // R1, C3-1: makeList

    @Test
    fun anIdTheRepositoryNeverAddedIsNotAListAndNothingOpens() =
        test {
            val library = listsPage()
            rec.phantomId = PHANTOM

            val result = library.createList("Co-op", "")

            assertEquals(NewListResult(null, ListFormProblem.NotAvailable), result)
        }

    @Test
    fun aSessionThatEndedWithoutTheRepositoryHearingStillGivesNoList() =
        test {
            val library = listsPage()
            session.value = AuthState.SignedOut

            val result = library.createList("Co-op", "")

            assertEquals(NewListResult(null, ListFormProblem.NotAvailable), result)
        }

    @Test
    fun aSessionEndedAndHeardSendsNothingAtAll() =
        test {
            val library = listsPage()
            real.sessionEnded()
            session.value = AuthState.SignedOut

            val result = library.createList("Co-op", "")

            assertEquals(NewListResult(null, ListFormProblem.NotAvailable), result)
            assertEquals(emptyList(), rec.createdLists)
        }

    @Test
    fun theProblemsComeInOrderNothingToSaveToTheLimitTheName() =
        test {
            val library = listsPage()
            repeat(50) { library.createList("List $it", "") }
            assertEquals(ListFormProblem.AtLimit, library.createList("", "").problem, "the limit before the name")
            real.sessionEnded()
            assertEquals(ListFormProblem.NotAvailable, library.createList("", "").problem, "nothing before the name")
        }

    // R2, C3-2: the picker's create

    private suspend fun TestScope.openPicker(): CollectionPickerViewModel {
        val picker = CollectionPickerViewModel(rec)
        picker.open(GAME)
        advanceUntilIdle()
        assertIs<PickerState.Open>(picker.state.value)
        return picker
    }

    @Test
    fun theTickGoesOnlyToAListThatIsInTheOverview() =
        test {
            val picker = openPicker()
            rec.phantomId = PHANTOM

            assertEquals(ListFormProblem.NotAvailable, picker.createList("Roguelikes"))

            assertEquals(emptyList(), rec.setOnList, "nothing is ticked on a list that does not exist")
        }

    @Test
    fun theLimitIsReadFromTheLiveOverviewNotTheLastShownState() =
        test {
            repeat(49) { real.createList("List $it", null) }
            advanceUntilIdle()
            val picker = openPicker()
            real.createList("Fiftieth", null)

            assertEquals(ListFormProblem.AtLimit, picker.createList("One more"))

            assertEquals(0, rec.createdLists.size, "no second list was made")
        }

    @Test
    fun aSessionThatEndedHasNoOverviewToCreateIn() =
        test {
            val picker = openPicker()
            real.sessionEnded()

            assertEquals(ListFormProblem.NotAvailable, picker.createList("X"))

            assertEquals(emptyList(), rec.createdLists)
            assertEquals(emptyList(), rec.setOnList)
        }

    @Test
    fun aNormalCreateTicksTheNewListOnceAndSaysSo() =
        test {
            val picker = openPicker()

            assertNull(picker.createList("Roguelikes"))
            advanceUntilIdle()

            val open = assertIs<PickerState.Open>(picker.state.value)
            assertTrue(open.lists.single().ticked)
            assertEquals(1, rec.setOnList.size)
            assertEquals(
                LibraryNoticeContent.AddedToList(
                    open.lists
                        .single()
                        .list.id,
                    "Roguelikes",
                ),
                real.notice.value?.content,
            )
        }

    @Test
    fun noSummaryIsNothingToSaveToBeforeTheName() =
        test {
            val picker = openPicker()
            real.sessionEnded()
            assertEquals(ListFormProblem.NotAvailable, picker.createList(""))
        }

    @Test
    fun theLimitComesBeforeTheNameInThePicker() =
        test {
            repeat(50) { real.createList("List $it", null) }
            advanceUntilIdle()
            val picker = openPicker()
            assertEquals(ListFormProblem.AtLimit, picker.createList(""))
        }

    // R3, C3-3: edit and delete on a list that is gone

    private val form get() = OfflineListForm(LIST, rec)

    private fun seedList() {
        backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
    }

    @Test
    fun aListThatLeftTheOverviewCannotBeEditedOrDeleted() =
        test {
            seedList()
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            advanceUntilIdle()
            backend.lists.remove(LIST)
            real.refreshSummary()
            advanceUntilIdle()
            assertTrue(list.state.value.notFound)

            assertEquals(ListFormProblem.NotAvailable, form.save("Renamed", "", isPublic = true))
            assertFalse(list.delete(), "nothing was sent")

            assertEquals(emptyList(), rec.edits)
            assertEquals(emptyList(), rec.deletes)
        }

    @Test
    fun aListWithoutAnOverviewCannotBeEditedOrDeleted() =
        test {
            seedList()
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            advanceUntilIdle()
            real.sessionEnded()

            assertEquals(ListFormProblem.NotAvailable, form.save("Renamed", "", isPublic = true))
            assertFalse(list.delete())
            assertEquals(emptyList(), rec.edits)
            assertEquals(emptyList(), rec.deletes)
        }

    @Test
    fun aListThatIsThereIsEditedAndDeletedOnce() =
        test {
            seedList()
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            advanceUntilIdle()

            assertNull(form.save("  Renamed ", " "))
            assertEquals(emptyList(), rec.publicChoices, "the choice was not touched")
            assertTrue(list.delete())

            assertEquals(listOf(LIST), rec.edits)
            assertEquals(listOf<Pair<String, String?>>("Renamed" to null), rec.edited, "cleaned, and no text is none")
            assertEquals(listOf(LIST), rec.deletes)
        }

    // R5: a read that was overtaken

    @Test
    fun aFailedReadOfTheGameLeftBehindDoesNotSpeakForTheGameShownNow() =
        test {
            backend.statuses[OTHER_GAME] = "playing"
            val shown = MutableStateFlow(GAME)
            rec.gameGates[GAME] = CompletableDeferred()
            rec.gameGates[OTHER_GAME] = CompletableDeferred()
            rec.gameAnswers[GAME] = LibraryRead.Failed(LibraryReadFailure.Network)
            val game = GameLibraryViewModel(shown, rec)
            game.load()
            advanceUntilIdle()
            shown.value = OTHER_GAME
            advanceUntilIdle()

            rec.gameGates.getValue(GAME).complete(Unit)
            advanceUntilIdle()
            assertEquals(GameLibraryState.Unknown, game.state.value, "the old game's failure is not this game's")

            rec.gameGates.getValue(OTHER_GAME).complete(Unit)
            advanceUntilIdle()
            assertEquals(GameLibraryState.InCollection(LibraryStatus.Playing), game.state.value)
        }

    @Test
    fun aFailureOfTheGameShownNowStillOffersTryAgain() =
        test {
            rec.gameAnswers[GAME] = LibraryRead.Failed(LibraryReadFailure.Network)
            val game = GameLibraryViewModel(MutableStateFlow(GAME), rec)
            game.load()
            advanceUntilIdle()
            assertEquals(GameLibraryState.Failed, game.state.value)
        }

    // R8: the picker across an account change

    @Test
    fun aPickerOpenForOneAccountNeverOpensForTheNext() =
        test {
            val picker = openPicker()
            real.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            val readsBefore = rec.gameReads.size

            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            assertEquals(PickerState.Closed, picker.state.value)
            assertEquals(readsBefore, rec.gameReads.size, "nothing was read for bob")
        }

    @Test
    fun aPickerOpenForOneAccountClosesWhenAnotherSignsInDirectly() =
        test {
            val picker = openPicker()
            real.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()
            assertEquals(PickerState.Closed, picker.state.value)
        }

    // R15 and R16: search and sort across sessions

    @Test
    fun theNextAccountStartsWithTheDefaultSortAndNoSearch() =
        test {
            val library = LibraryViewModel(LibrarySection.Playing, rec)
            library.load()
            advanceUntilIdle()
            library.setSort(LibrarySort.Name)
            library.setSearch("ann game")
            advanceTimeBy(1.seconds)
            advanceUntilIdle()
            assertEquals(LibrarySort.Name, rec.shelves.last().sort)
            real.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()

            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            val request = rec.shelves.last()
            assertEquals(LibrarySort.Added, request.sort)
            assertNull(request.query)
            val pager = library.state.value.pager!!
            assertEquals(LibrarySort.Added, pager.sort)
            assertEquals("", pager.searchText)
        }

    @Test
    fun aSortAndSearchSetBeforeTheSessionIsKnownSurviveItsArrival() =
        test {
            session.value = AuthState.Unknown
            val library = LibraryViewModel(LibrarySection.Playing, rec)
            library.load()
            library.setSort(LibrarySort.Name)
            library.setSearch("zel")
            advanceTimeBy(300.milliseconds)
            advanceUntilIdle()

            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()

            val pager = library.state.value.pager!!
            assertEquals(LibrarySort.Name, pager.sort)
            assertEquals("zel", pager.searchText)
            assertEquals("zel", pager.query)
            val request = rec.shelves.last()
            assertEquals(LibrarySort.Name, request.sort)
            assertEquals("zel", request.query)
        }

    @Test
    fun aListPageKeepsWhatWasSetBeforeTheSessionWasKnownToo() =
        test {
            seedList()
            session.value = AuthState.Unknown
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            list.setSort(LibrarySort.Name)
            list.setSearch("co")
            advanceTimeBy(300.milliseconds)
            advanceUntilIdle()

            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()

            val pager = list.state.value.pager
            assertEquals(LibrarySort.Name, pager.sort)
            assertEquals("co", pager.query)
        }

    @Test
    fun nothingIsReadWhileTheSessionIsUnknownEvenAfterASortOrSearch() =
        test {
            session.value = AuthState.Unknown
            val library = LibraryViewModel(LibrarySection.Playing, rec)
            library.load()
            library.setSort(LibrarySort.Name)
            library.setSearch("zel")
            advanceTimeBy(1.seconds)
            advanceUntilIdle()
            assertEquals(emptyList(), rec.shelves)
        }

    @Test
    fun aReadOfTheGameLeftBehindIsCancelledWhenAnotherGameIsShown() =
        test {
            val shown = MutableStateFlow(GAME)
            rec.gameGates[GAME] = CompletableDeferred()
            rec.gameGates[OTHER_GAME] = CompletableDeferred()
            val game = GameLibraryViewModel(shown, rec)
            game.load()
            advanceUntilIdle()

            shown.value = OTHER_GAME
            advanceUntilIdle()

            assertEquals(listOf(GAME), rec.cancelledReads)
        }

    @Test
    fun whatWasSetWhileNoOneWasSignedInIsNotKeptForADifferentAccount() =
        test {
            val library = LibraryViewModel(LibrarySection.Playing, rec)
            library.load()
            advanceUntilIdle()
            real.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            // A screen that was away re-applies what the first account typed while nobody is signed in.
            library.setSort(LibrarySort.Name)
            library.setSearch("annsecret")

            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            val request = rec.shelves.last()
            assertNull(request.query)
            assertEquals(LibrarySort.Added, request.sort)
        }

    @Test
    fun theSameOnAListPage() =
        test {
            seedList()
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            advanceUntilIdle()
            real.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            list.setSearch("annsecret")

            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            assertNull(list.state.value.pager.query)
            assertEquals("", list.state.value.pager.searchText)
        }

    @Test
    fun anotherAccountSigningInDirectlyIsToldToAListFormByTheCountOfAccountChanges() =
        test {
            seedList()
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            advanceUntilIdle()
            val ann = list.state.value.accountChanges

            // No sign-out between: the page never saw nobody, only a different account.
            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            assertTrue(list.state.value.accountChanges > ann)
        }

    @Test
    fun theSameAccountSigningInAgainStartsCleanToo() =
        test {
            val library = LibraryViewModel(LibrarySection.Playing, rec)
            library.load()
            advanceUntilIdle()
            real.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            library.setSearch("annsecret")
            library.setSort(LibrarySort.Name)

            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()

            val request = rec.shelves.last()
            assertNull(request.query)
            assertEquals(LibrarySort.Added, request.sort)
        }

    @Test
    fun theSameAccountOnAListPageToo() =
        test {
            seedList()
            val list = LibraryListViewModel(LIST, rec)
            list.load()
            advanceUntilIdle()
            real.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            list.setSearch("annsecret")

            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()

            assertNull(list.state.value.pager.query)
        }
}
