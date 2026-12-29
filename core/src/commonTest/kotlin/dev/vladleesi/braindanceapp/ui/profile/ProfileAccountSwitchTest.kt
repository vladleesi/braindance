// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

/**
 * The account changes under a screen without a sign-out in between, as when a cookie refresh answers for another
 * account. Nothing of the first account may show or be sent for the second.
 */
class ProfileAccountSwitchTest : ViewModelTest() {
    private val ann = ProfileHarness.OwnState(handle = "ann_plays", displayName = "Ann", bio = "Ann's bio")
    private val bob = ProfileHarness.OwnState(handle = "bob_plays", displayName = "Bob")

    private suspend fun TestScope.settingsFor(harness: ProfileHarness): ProfileSettingsViewModel {
        harness.restore()
        val viewModel = ProfileSettingsViewModel(harness.profiles, harness.auth, analytics = noAnalytics)
        viewModel.load()
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun settingsDropsTheFirstAccountAtOnceAndShowsNoneOfItWhileTheSecondIsRead() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            val viewModel = settingsFor(harness)
            assertEquals("ann_plays", assertIs<ProfileSettingsState.Ready>(viewModel.state.value).saved.handle)

            harness.mine = bob
            harness.getGate = CompletableDeferred()
            harness.switchTo("bob")
            runCurrent()
            assertEquals(ProfileSettingsState.Loading, viewModel.state.value, "A's settings are gone while B's load")

            harness.getGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals("bob_plays", assertIs<ProfileSettingsState.Ready>(viewModel.state.value).saved.handle)
        }

    @Test
    fun aFailedReadOfTheSecondAccountLeavesAFailureAndNotTheFirstAccountsSettings() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            val viewModel = settingsFor(harness)

            harness.getMineStatus = HttpStatusCode.ServiceUnavailable
            harness.switchTo("bob")
            advanceUntilIdle()

            assertIs<ProfileSettingsState.Failed>(viewModel.state.value)
            assertEquals(emptyList(), harness.patches(), "nothing was sent")
        }

    @Test
    fun aSaveStartedForTheFirstAccountNeverLandsOnTheSecond() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            val viewModel = settingsFor(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate
            viewModel.save("Ann Typed", "ann_plays", "Ann's bio")
            runCurrent()

            harness.mine = bob
            harness.switchTo("bob")
            advanceUntilIdle()
            gate.complete(Unit)
            advanceUntilIdle()

            val state = assertIs<ProfileSettingsState.Ready>(viewModel.state.value)
            assertEquals("bob_plays", state.saved.handle)
            assertEquals("Bob", state.saved.displayName, "nothing typed for the first account is shown")
            assertEquals(null, state.saved.bio)
            assertEquals(
                FormSave.Idle,
                state.form,
                "a save that ended for the first account says nothing on the second",
            )
            assertNotEquals(0, state.account, "the form is told another account was read")
        }

    @Test
    fun aSwitchSavingForTheFirstAccountLeavesNoMessageAndNoSpinnerOnTheSecond() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            val viewModel = settingsFor(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate
            harness.patchStatus = HttpStatusCode.Forbidden
            harness.patchCode = "profile_hidden"
            viewModel.setSwitch(ProfileSwitch.Public, true)
            runCurrent()

            harness.mine = bob
            harness.switchTo("bob")
            advanceUntilIdle()
            gate.complete(Unit)
            advanceUntilIdle()

            val state = assertIs<ProfileSettingsState.Ready>(viewModel.state.value)
            assertEquals(emptyMap(), state.messages, "the first account's refusal is not the second's")
            assertEquals(emptySet(), state.saving)
            assertEquals(false, state.isPublic)
        }

    @Test
    fun aSwitchOfTheSecondAccountIsNotDroppedBecauseTheFirstAccountsSendEnded() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            val viewModel = settingsFor(harness)
            val first = CompletableDeferred<Unit>()
            harness.patchGate = first
            viewModel.setSwitch(ProfileSwitch.Games, true)
            runCurrent()

            val second = CompletableDeferred<Unit>()
            harness.patchGate = second
            harness.mine = bob
            harness.switchTo("bob")
            advanceUntilIdle()
            viewModel.setSwitch(ProfileSwitch.Games, true)
            runCurrent()

            // The first account's request ends. It must not release the second account's switch.
            first.complete(Unit)
            runCurrent()
            viewModel.setSwitch(ProfileSwitch.Games, false)
            runCurrent()
            second.complete(Unit)
            advanceUntilIdle()

            val state = assertIs<ProfileSettingsState.Ready>(viewModel.state.value)
            assertFalse(state.showsGames, "the last choice is the one that shows")
            assertFalse(harness.mine.showGames, "and the one that was saved")
        }

    @Test
    fun theOwnProfileLinkReadsNothingUntilAsked() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            harness.restore()
            val link = OwnProfileViewModel(harness.profiles, harness.auth)
            advanceUntilIdle()
            assertEquals(emptyList(), harness.paths().filter { "/v1/me/profile" in it }, "startup reads nothing")
            assertEquals(null, link.handle.value)

            link.refresh()
            advanceUntilIdle()
            assertEquals("ann_plays", link.handle.value)
            assertEquals(1, harness.paths().count { "/v1/me/profile" in it })
        }

    @Test
    fun theOwnProfileLinkKeepsItsAnswerForTheSessionAndReadsAgainAfterASaveOrAnotherAccount() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            harness.restore()
            val link = OwnProfileViewModel(harness.profiles, harness.auth)
            link.refresh()
            advanceUntilIdle()
            link.refresh()
            advanceUntilIdle()
            assertEquals(1, harness.paths().count { "GET /v1/me/profile" in it }, "a second ask inside the age is free")

            harness.profiles.change(displayName = "Ann Again")
            advanceUntilIdle()
            link.refresh()
            advanceUntilIdle()
            assertEquals(3, harness.paths().count { "/v1/me/profile" in it }, "a save makes the answer old")

            harness.mine = bob
            harness.switchTo("bob")
            advanceUntilIdle()
            assertEquals(null, link.handle.value, "the first account's username is gone at once")
            link.refresh()
            advanceUntilIdle()
            assertEquals("bob_plays", link.handle.value)
        }

    @Test
    fun theOwnProfileLinkNeverShowsAReadThatEndedAfterTheAccountChanged() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            harness.restore()
            val link = OwnProfileViewModel(harness.profiles, harness.auth)
            harness.getGate = CompletableDeferred()
            link.refresh()
            runCurrent()

            harness.mine = bob
            harness.switchTo("bob")
            advanceUntilIdle()
            harness.getGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(null, link.handle.value, "A's answer arrived after B signed in: nobody's")
        }

    @Test
    fun aPublicProfileWaitsInsteadOfShowingTheFirstAccountsOwnPrivateNotice() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ann
            harness.restore()
            val page =
                PublicProfileViewModel(
                    "ann_plays",
                    UserSection.Overview,
                    null,
                    harness.profiles,
                    harness.auth,
                )
            page.load()
            advanceUntilIdle()
            assertIs<PublicProfileState.OwnPrivate>(page.state.value)

            harness.mine = bob
            harness.getGate = CompletableDeferred()
            harness.switchTo("bob")
            runCurrent()
            assertEquals(PublicProfileState.Loading, page.state.value, "A's private notice is not shown to B")

            harness.getGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(PublicProfileState.NotAvailable, page.state.value)
        }
}
