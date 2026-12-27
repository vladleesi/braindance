// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.ListSummary
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.profile.ProfileHarness
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

/** A list's public address: only for a public list on a public profile that has a username. */
class ListPublicAddressTest : ViewModelTest() {
    private suspend fun TestScope.handleOf(
        isPublic: Boolean,
        profile: ProfileHarness.OwnState,
    ): String? {
        val base = FakeLibraryRepository.emptySummary()
        val summary = base.copy(lists = listOf(ListSummary(LIST_ID, "Co-op", null, 0, emptyList(), isPublic)))
        val harness = ProfileHarness(dispatcher)
        harness.mine = profile
        harness.restore()
        val page = LibraryListViewModel(LIST_ID, FakeLibraryRepository(initialSummary = summary), harness.profiles)
        page.load()
        advanceUntilIdle()
        return page.state.value.publicHandle
    }

    @Test
    fun aPublicListOnAPublicProfileHasThePlayersPublicAddress() =
        runTest(dispatcher) {
            val profile = ProfileHarness.OwnState(handle = "Ann_Plays", publicProfile = true)
            assertEquals("Ann_Plays", handleOf(true, profile))
        }

    @Test
    fun aPrivateListOrAPrivateOrHiddenProfileHasNoPublicAddress() =
        runTest(dispatcher) {
            assertNull(handleOf(false, ProfileHarness.OwnState(handle = "Ann_Plays", publicProfile = true)))
            assertNull(handleOf(true, ProfileHarness.OwnState(handle = "Ann_Plays", publicProfile = false)))
            assertNull(
                handleOf(true, ProfileHarness.OwnState(handle = "Ann_Plays", publicProfile = true, hidden = true)),
            )
        }

    @Test
    fun anAddressReadForTheFirstAccountNeverReachesTheSecond() =
        runTest(dispatcher) {
            val summary =
                FakeLibraryRepository.emptySummary().copy(
                    lists = listOf(ListSummary(LIST_ID, "Co-op", null, 0, emptyList(), true)),
                )
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", publicProfile = true)
            harness.restore()
            val library = FakeLibraryRepository(initialAccount = AuthState.SignedIn("ann"), initialSummary = summary)
            val gate = CompletableDeferred<Unit>()
            harness.getGate = gate
            val page = LibraryListViewModel(LIST_ID, library, harness.profiles)
            page.load()
            runCurrent()

            library.signIn("bob", summary)
            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(page.state.value.publicHandle, "ann's username is not bob's address")
        }

    @Test
    fun aRenamedUsernameChangesTheAddressTheNextShareUses() =
        runTest(dispatcher) {
            val summary =
                FakeLibraryRepository.emptySummary().copy(
                    lists = listOf(ListSummary(LIST_ID, "Co-op", null, 0, emptyList(), true)),
                )
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = true)
            harness.restore()
            val page = LibraryListViewModel(LIST_ID, FakeLibraryRepository(initialSummary = summary), harness.profiles)
            page.load()
            advanceUntilIdle()
            assertEquals("ann_plays", page.state.value.publicHandle)

            harness.profiles.change(handle = "ann_renamed")
            advanceUntilIdle()

            assertEquals("ann_renamed", page.state.value.publicHandle)
        }

    // ---- What a link to a public list holds ----

    private fun summaryOf(vararg lists: ListSummary) = FakeLibraryRepository.emptySummary().copy(lists = lists.toList())

    private fun list(
        id: String,
        isPublic: Boolean = true,
    ) = ListSummary(id, "List ${id.take(4)}", null, 0, emptyList(), isPublic)

    @Test
    fun aListNoOtherListStartsLikeIsLinkedByItsFirstEightCharacters() {
        val summary = summaryOf(list(LIST_ID), list(OTHER_LIST_ID), list(PRIVATE_LIST_ID, isPublic = false))
        assertEquals(LIST_ID.take(8), summary.linkId(LIST_ID))
        assertEquals(OTHER_LIST_ID.take(8), summary.linkId(OTHER_LIST_ID))
        assertEquals(PRIVATE_LIST_ID.take(8), summary.linkId(PRIVATE_LIST_ID))
    }

    @Test
    fun anotherListThatStartsTheSamePublicOrPrivateKeepsBothLinksWhole() {
        for (isPublic in listOf(true, false)) {
            val summary = summaryOf(list(LIST_ID), list(SAME_START_LIST_ID, isPublic))
            assertEquals(LIST_ID, summary.linkId(LIST_ID), "public: $isPublic")
            assertEquals(SAME_START_LIST_ID, summary.linkId(SAME_START_LIST_ID), "public: $isPublic")
        }
    }

    @Test
    fun theListItselfNeverCountsAndASharedStartOfSevenCharactersIsNoCollision() {
        assertEquals(LIST_ID.take(8), summaryOf(list(LIST_ID)).linkId(LIST_ID))
        assertEquals(LIST_ID.take(8), summaryOf(list(LIST_ID), list(SEVEN_SAME_LIST_ID)).linkId(LIST_ID))
        assertEquals(LIST_ID.take(8), summaryOf(list(LIST_ID.uppercase())).linkId(LIST_ID), "case is not a start")
    }

    @Test
    fun aSummaryThatIsNotKnownYetGivesTheWholeId() =
        runTest(dispatcher) {
            val page = LibraryListViewModel(LIST_ID, FakeLibraryRepository(initialSummary = null), null)
            page.load()
            advanceUntilIdle()
            assertEquals(LIST_ID, page.state.value.linkId)
        }

    @Test
    fun aCollisionThatAppearsMakesTheNextLinkWholeAndOneThatGoesMakesItShortAgain() =
        runTest(dispatcher) {
            val alone = summaryOf(list(LIST_ID))
            val library = FakeLibraryRepository(initialSummary = alone)
            val page = LibraryListViewModel(LIST_ID, library, null)
            page.load()
            advanceUntilIdle()
            assertEquals(LIST_ID.take(8), page.state.value.linkId)

            library.setSummary(summaryOf(list(LIST_ID), list(SAME_START_LIST_ID, isPublic = false)))
            advanceUntilIdle()
            assertEquals(LIST_ID, page.state.value.linkId)

            library.setSummary(alone)
            advanceUntilIdle()
            assertEquals(LIST_ID.take(8), page.state.value.linkId)
        }
}

private const val OTHER_LIST_ID = "9c1d2e3f-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val PRIVATE_LIST_ID = "b0a1c2d3-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val SAME_START_LIST_ID = "4b1f3a2e-1111-4e6f-8a7b-9c0d1e2f3a4b"
private const val SEVEN_SAME_LIST_ID = "4b1f3a2f-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
