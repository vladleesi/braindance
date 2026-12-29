// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.failingAnalytics
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What Settings' Public profile reports to visit counting: one `make_public` when the backend confirmed that a profile
 * that was not public became public, and nothing for the other two switches, the form, a refusal, a profile that was
 * public already, or turning it off.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileSettingsAnalyticsTest : ViewModelTest() {
    private val analytics = RecordingAnalytics()
    private val madePublic = "make_public" to mapOf("content_type" to "profile")

    private suspend fun TestScope.open(harness: ProfileHarness): ProfileSettingsViewModel {
        harness.restore()
        val viewModel = ProfileSettingsViewModel(harness.profiles, harness.auth, analytics)
        viewModel.load()
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun aConfirmedPublicProfileIsReportedOnceAndNotBeforeTheAnswer() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            harness.patchGate = CompletableDeferred()

            viewModel.setSwitch(ProfileSwitch.Public, true)
            runCurrent()
            assertEquals(emptyList(), analytics.reported, "the press is not the confirmation")

            harness.patchGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(madePublic), analytics.reported)
        }

    @Test
    fun aSwitchStaysOnWhenCountingFails() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            harness.restore()
            val viewModel =
                ProfileSettingsViewModel(
                    harness.profiles,
                    harness.auth,
                    failingAnalytics(),
                )
            viewModel.load()
            advanceUntilIdle()

            viewModel.setSwitch(ProfileSwitch.Public, true)
            advanceUntilIdle()

            assertEquals(true, harness.mine.publicProfile, "the backend has it")
            assertEquals(1, harness.patches().size)
        }

    @Test
    fun theOtherTwoSwitchesAndTheFormReportNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)

            viewModel.setSwitch(ProfileSwitch.Games, true)
            viewModel.setSwitch(ProfileSwitch.Wishlist, true)
            advanceUntilIdle()
            viewModel.save("Ann", "Ann_Plays", "Hello")
            advanceUntilIdle()

            assertEquals(3, harness.patches().size, "the three changes were saved")
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun anotherSwitchAnsweredWithAPublicProfileReportsNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            // Another device made the profile public after this page read it, so every answer now says public.
            harness.mine = harness.mine.copy(publicProfile = true)

            viewModel.setSwitch(ProfileSwitch.Games, true)
            viewModel.setSwitch(ProfileSwitch.Wishlist, true)
            advanceUntilIdle()

            assertEquals(2, harness.patches().size)
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aRefusedChoiceReportsNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            for (
            (status, code) in
            listOf(
                HttpStatusCode.Forbidden to "profile_hidden",
                HttpStatusCode.BadRequest to "handle_required",
                HttpStatusCode.TooManyRequests to "rate_limited",
                HttpStatusCode.InternalServerError to "internal",
            )
            ) {
                harness.patchStatus = status
                harness.patchCode = code
                viewModel.setSwitch(ProfileSwitch.Public, true)
                advanceUntilIdle()
            }

            assertEquals(emptyList(), analytics.reported)
            assertEquals(false, harness.mine.publicProfile)
        }

    @Test
    fun aProfileThatWasPublicAlreadyReportsNothingAndTurningItOffAndOnReportsAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", publicProfile = true)
            val viewModel = open(harness)

            viewModel.setSwitch(ProfileSwitch.Public, true)
            advanceUntilIdle()
            assertEquals(emptyList(), analytics.reported, "nothing changed")

            viewModel.setSwitch(ProfileSwitch.Public, false)
            advanceUntilIdle()
            assertEquals(emptyList(), analytics.reported, "turning it off is no news")

            viewModel.setSwitch(ProfileSwitch.Public, true)
            advanceUntilIdle()
            assertEquals(listOf(madePublic), analytics.reported)
        }

    @Test
    fun onOffOnBeforeTheFirstAnswerReportsWhatTheBackendConfirmedOnce() =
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
            harness.patchGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("""{"public_profile":true}"""), harness.patches())
            assertEquals(listOf(madePublic), analytics.reported)
        }

    @Test
    fun onThenOffBeforeTheFirstAnswerReportsTheConfirmedOnAndNotTheOff() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate

            viewModel.setSwitch(ProfileSwitch.Public, true)
            runCurrent()
            viewModel.setSwitch(ProfileSwitch.Public, false)
            harness.patchGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("""{"public_profile":true}""", """{"public_profile":false}"""), harness.patches())
            assertEquals(listOf(madePublic), analytics.reported)
        }

    @Test
    fun aChoiceAnsweredAfterAnotherAccountSignedInReportsNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays")
            val viewModel = open(harness)
            val gate = CompletableDeferred<Unit>()
            harness.patchGate = gate
            viewModel.setSwitch(ProfileSwitch.Public, true)
            runCurrent()

            harness.switchTo("bob")
            runCurrent()
            harness.patchGate = null
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), analytics.reported)
        }
}
