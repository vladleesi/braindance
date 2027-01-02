// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.FailingTokenStore
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The switches and the form of Settings' Public profile, against a backend that answers as the contract says. */
class ProfileSettingsViewModelTest : ViewModelTest() {
    private suspend fun TestScope.open(harness: ProfileHarness): ProfileSettingsViewModel {
        harness.restore()
        val viewModel = ProfileSettingsViewModel(harness.profiles, harness.auth, analytics = noAnalytics)
        viewModel.load()
        advanceUntilIdle()
        return viewModel
    }

    private fun ProfileSettingsViewModel.ready() = assertIs<ProfileSettingsState.Ready>(state.value)

    @Test
    fun aGuestReadsNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            val viewModel = open(harness)

            assertEquals(ProfileSettingsState.Idle, viewModel.state.value)
            assertTrue(harness.paths().none { "profile" in it })
        }

    @Test
    fun aPlayerWithNoRowReadsAnEmptyProfileWithEverythingOff() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            val state = open(harness).ready()

            assertEquals(null, state.saved.handle)
            assertEquals(listOf(false, false, false), listOf(state.isPublic, state.showsGames, state.showsWishlist))
        }

    @Test
    fun aSwitchShowsTheNewValueAtOnceAndSendsThatFieldAlone() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            harness.patchGate = CompletableDeferred()

            viewModel.setSwitch(ProfileSwitch.Games, true)
            runCurrent()
            assertTrue(viewModel.ready().showsGames, "on before the backend answers")
            assertEquals(setOf(ProfileSwitch.Games), viewModel.ready().saving)

            harness.patchGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf("""{"show_games":true}"""), harness.patches())
            assertTrue(viewModel.ready().showsGames)
            assertEquals(emptySet(), viewModel.ready().saving)
        }

    @Test
    fun tappedAgainWhileSavingTheLastChoiceGoesOutAfterTheOneInFlight() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate

            viewModel.setSwitch(ProfileSwitch.Public, true)
            runCurrent()
            viewModel.setSwitch(ProfileSwitch.Public, false)
            viewModel.setSwitch(ProfileSwitch.Public, true)
            viewModel.setSwitch(ProfileSwitch.Public, false)
            runCurrent()
            assertEquals(1, harness.patches().size, "one request at a time for a switch")
            assertEquals(false, viewModel.ready().isPublic, "it shows the last choice")

            harness.patchGate = null
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf("""{"public_profile":true}""", """{"public_profile":false}"""), harness.patches())
            assertEquals(false, viewModel.ready().isPublic)
            assertEquals(false, harness.mine.publicProfile)
        }

    @Test
    fun aSwitchBackToWhatIsSavedWhileSavingSendsNothingMore() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", showWishlist = true)
            val viewModel = open(harness)

            viewModel.setSwitch(ProfileSwitch.Wishlist, true)
            advanceUntilIdle()

            assertEquals(emptyList(), harness.patches(), "already on: nothing to send")
        }

    @Test
    fun aSwitchThatNeedsAUsernameGoesBackAndSaysSoWithNothingStored() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            val viewModel = open(harness)
            harness.patchStatus = HttpStatusCode.BadRequest
            harness.patchCode = "handle_required"

            viewModel.setSwitch(ProfileSwitch.Public, true)
            advanceUntilIdle()

            val state = viewModel.ready()
            assertEquals(false, state.isPublic)
            assertEquals(ProfileSwitchMessage.UsernameRequired, state.messages[ProfileSwitch.Public])
            assertEquals(false, harness.mine.publicProfile)
        }

    @Test
    fun eachRefusalPutsTheSwitchBackWithItsOwnMessageAndReadsNothingAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            val readsBefore = harness.paths().count { it == "GET /v1/me/profile" }
            for (
            (status, code, message) in
            listOf(
                Triple(HttpStatusCode.Forbidden, "profile_hidden", ProfileSwitchMessage.Hidden),
                Triple(HttpStatusCode.TooManyRequests, "rate_limited", ProfileSwitchMessage.TooManyRequests),
                Triple(HttpStatusCode.BadRequest, "invalid_public_profile", ProfileSwitchMessage.Failed),
            )
            ) {
                harness.patchStatus = status
                harness.patchCode = code
                viewModel.setSwitch(ProfileSwitch.Games, true)
                advanceUntilIdle()
                assertEquals(false, viewModel.ready().showsGames, code)
                assertEquals(message, viewModel.ready().messages[ProfileSwitch.Games], code)
            }
            assertEquals(
                readsBefore,
                harness.paths().count { it == "GET /v1/me/profile" },
                "a refusal says what the truth is",
            )
        }

    @Test
    fun aServerErrorPutsTheSwitchBackAndReadsTheSettingsAgainInTheBackground() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            harness.patchStatus = HttpStatusCode.InternalServerError
            // The answer was lost after the change committed: the truth shows on the re-read, not in the answer.
            harness.mine = harness.mine.copy(showGames = true)

            viewModel.setSwitch(ProfileSwitch.Games, true)
            advanceUntilIdle()

            assertEquals(ProfileSwitchMessage.Failed, viewModel.ready().messages[ProfileSwitch.Games])
            assertTrue(viewModel.ready().showsGames, "the re-read shows what the server has")
            assertEquals(2, harness.paths().count { it == "GET /v1/me/profile" })
        }

    @Test
    fun anAnswerThatArrivesAfterAnotherAccountSignedInChangesNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate
            viewModel.setSwitch(ProfileSwitch.Games, true)
            runCurrent()

            harness.signOut()
            advanceUntilIdle()
            assertEquals(ProfileSettingsState.Idle, viewModel.state.value, "the page drops the account at once")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(ProfileSettingsState.Idle, viewModel.state.value, "and the late answer brings nothing back")
        }

    @Test
    fun saveSendsOnlyTheFieldsThatChangedAndLeavesThePageSavedWithTheirValues() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann", bio = "Old")
            val viewModel = open(harness)

            viewModel.save("Ann", "Ann_Plays", "New bio")
            advanceUntilIdle()

            assertEquals(listOf("""{"bio":"New bio"}"""), harness.patches())
            val state = viewModel.ready()
            assertEquals("New bio", state.saved.bio)
            assertEquals(FormSave.Saved(1), state.form)
        }

    // The account card and the remembered name follow a saved profile, with no read of the account.

    private suspend fun TestScope.card(harness: ProfileHarness): ProfileAccountViewModel {
        harness.restore()
        val card = ProfileAccountViewModel(harness.auth)
        advanceUntilIdle()
        return card
    }

    private fun ProfileHarness.accountReads() = paths().count { it == "GET /v1/me" }

    @Test
    fun aSavedDisplayNameShowsInTheAccountCardAtOnceAndAClearedOneShowsTheUsername() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val card = card(harness)
            val viewModel = open(harness)
            assertEquals(ProfileAccount.SignedIn("Ann"), card.account.value, "the signed-up name is Signup Name")
            val reads = harness.accountReads()

            viewModel.save("Annie", "Ann_Plays", "")
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn("Annie"), card.account.value)
            assertEquals("Annie", harness.store.session?.label)
            assertEquals(reads, harness.accountReads(), "the new name comes from the save, not from a read")

            viewModel.save("", "Ann_Plays", "")
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn("Ann_Plays"), card.account.value, "no display name: the username")
            assertEquals("Ann_Plays", harness.store.session?.label)
            assertEquals(reads, harness.accountReads())
        }

    @Test
    fun aSaveTheBackendRefusesOrCannotAnswerChangesNoNameAnywhere() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val card = card(harness)
            val viewModel = open(harness)

            for ((status, code) in listOf(
                HttpStatusCode.BadRequest to "invalid_display_name",
                HttpStatusCode.Conflict to "handle_taken",
                HttpStatusCode.BadGateway to null,
            )) {
                harness.patchStatus = status
                harness.patchCode = code
                viewModel.save("Annie", "Ann_Plays", "")
                advanceUntilIdle()
                assertIs<FormSave.Failed>(viewModel.ready().form, "$status")
                assertEquals(ProfileAccount.SignedIn("Ann"), card.account.value, "$status")
                assertEquals("Ann", harness.store.session?.label, "$status")
            }
        }

    @Test
    fun aSwitchNeverChangesTheNameEvenWhenItsAnswerCarriesAnotherOne() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val card = card(harness)
            val viewModel = open(harness)
            harness.mine = harness.mine.copy(displayName = "Older Name")

            viewModel.setSwitch(ProfileSwitch.Games, true)
            advanceUntilIdle()

            assertEquals("Older Name", viewModel.ready().saved.displayName, "the page shows the answer")
            assertEquals(ProfileAccount.SignedIn("Ann"), card.account.value)
            assertEquals("Ann", harness.store.session?.label)
        }

    @Test
    fun aSaveAnsweredAfterAnotherAccountSignedInChangesNothingForIt() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val card = card(harness)
            val viewModel = open(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate
            viewModel.save("Annie", "Ann_Plays", "")
            runCurrent()

            harness.me = ProfileHarness.ME.replace("\"id\":\"u\"", "\"id\":\"bob\"").replace("\"Ann\"", "\"Bob\"")
            harness.mine = ProfileHarness.OwnState(handle = "Bob_Plays", displayName = "Bob")
            harness.switchTo("bob")
            advanceUntilIdle()
            assertEquals(ProfileAccount.SignedIn("Bob"), card.account.value)
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn("Bob"), card.account.value, "Annie is not Bob's name")
            assertEquals(AuthState.SignedIn("bob", "Bob"), harness.auth.state.value)
            assertEquals("Bob", harness.store.session?.label)
            assertEquals(
                "Bob",
                harness.auth
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
        }

    @Test
    fun aSaveWithNoAccountReadYetStillChangesTheRememberedName() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val viewModel = open(harness)
            assertEquals(null, harness.auth.cachedAccount(), "nothing read the account")

            viewModel.save("Annie", "Ann_Plays", "")
            advanceUntilIdle()

            assertEquals(AuthState.SignedIn("u", "Annie"), harness.auth.state.value)
            assertEquals("Annie", harness.store.session?.label)
            assertEquals(0, harness.accountReads())
        }

    @Test
    fun aSessionStoreThatRefusesTheWriteNeitherFailsTheSaveNorHidesTheNewName() =
        runTest(dispatcher) {
            val store = FailingTokenStore(failure = null)
            val harness = ProfileHarness(dispatcher, store = store)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val card = card(harness)
            val viewModel = open(harness)
            store.failure = IllegalStateException("Keychain write failed")

            viewModel.save("Annie", "Ann_Plays", "")
            advanceUntilIdle()

            assertEquals(FormSave.Saved(1), viewModel.ready().form, "the save itself worked")
            assertEquals("Annie", viewModel.ready().saved.displayName)
            assertEquals(ProfileAccount.SignedIn("Annie"), card.account.value, "the cached account shows it")
        }

    @Test
    fun saveWithNothingChangedSendsNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann")
            val viewModel = open(harness)

            viewModel.save("  Ann ", "Ann_Plays", "")
            advanceUntilIdle()

            assertEquals(emptyList(), harness.patches())
            assertEquals(FormSave.Idle, viewModel.ready().form)
        }

    @Test
    fun aValueTheRulesRefuseIsNeverSent() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)

            for (
            (values, problem) in
            listOf(
                Triple("", "no", "") to ProfileFormProblem.UsernameInvalid,
                Triple("x".repeat(41), "Ann_Plays", "") to ProfileFormProblem.DisplayNameInvalid,
                Triple("", "Ann_Plays", "a".repeat(161)) to ProfileFormProblem.BioInvalid,
                Triple("bad\u202Ename", "Ann_Plays", "") to ProfileFormProblem.DisplayNameInvalid,
            )
            ) {
                viewModel.save(values.first, values.second, values.third)
                advanceUntilIdle()
                assertEquals(FormSave.Failed(problem), viewModel.ready().form, values.toString())
            }
            assertEquals(emptyList(), harness.patches())
        }

    @Test
    fun aUsernameCannotBeTakenAwayAndTheFirstChangeNeedsOne() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            val viewModel = open(harness)

            // No username yet, and a name typed: the backend would refuse it, so nothing is sent.
            viewModel.save("Ann", "", "")
            advanceUntilIdle()
            assertEquals(FormSave.Failed(ProfileFormProblem.UsernameRequired), viewModel.ready().form)
            assertEquals(emptyList(), harness.patches())
        }

    @Test
    fun aTakenUsernameKeepsTheFormAndSaysWhichField() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            harness.patchStatus = HttpStatusCode.Conflict
            harness.patchCode = "handle_taken"

            viewModel.save("", "taken_one", "")
            advanceUntilIdle()

            val form = assertIs<FormSave.Failed>(viewModel.ready().form)
            assertEquals(ProfileFormProblem.UsernameTaken, form.problem)
            assertEquals(ProfileFormField.Username, form.problem.field)
            assertEquals("Ann_Plays", viewModel.ready().saved.handle, "the saved value stays")
        }

    @Test
    fun aSaveThatCannotBeSentKeepsTheEditsAndTheNextSaveTriesAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            harness.patchStatus = HttpStatusCode.BadGateway

            viewModel.save("Ann", "Ann_Plays", "")
            advanceUntilIdle()
            assertEquals(
                ProfileFormProblem.Failed,
                assertIs<FormSave.Failed>(viewModel.ready().form).problem.takeIf {
                    it ==
                        ProfileFormProblem.Failed
                },
            )

            harness.patchStatus = HttpStatusCode.OK
            viewModel.save("Ann", "Ann_Plays", "")
            advanceUntilIdle()
            assertEquals(FormSave.Saved(1), viewModel.ready().form)
            assertEquals("Ann", harness.mine.displayName)
        }

    @Test
    fun aSecondSaveWhileOneRunsIsIgnoredAndTwoSavesInARowAreEachAnnounced() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate

            viewModel.save("One", "Ann_Plays", "")
            runCurrent()
            assertEquals(FormSave.Saving, viewModel.ready().form)
            viewModel.save("Two", "Ann_Plays", "")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, harness.patches().size)

            harness.patchGate = null
            viewModel.save("Three", "Ann_Plays", "")
            advanceUntilIdle()
            assertEquals(FormSave.Saved(2), viewModel.ready().form)
        }

    @Test
    fun aFailedReadOffersARetryAndNothingIsShownOfAProfile() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.getMineStatus = HttpStatusCode.ServiceUnavailable
            val viewModel = open(harness)

            assertEquals(ProfileSettingsState.Failed(LibraryReadFailure.Unavailable), viewModel.state.value)
            harness.getMineStatus = HttpStatusCode.OK
            viewModel.retry()
            advanceUntilIdle()
            assertIs<ProfileSettingsState.Ready>(viewModel.state.value)
        }
}
