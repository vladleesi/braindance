// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Back and repeated presses around the claim, the sign-in methods that never claim, and what the screen and the
 * reports keep of the name.
 */
class SignInUsernameBackTest : SignUpTestBase() {
    @Test
    fun backDuringVerifyDoesNothingAndTheClaimGoesOn() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { verifyGate = CompletableDeferred() }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            runCurrent()
            val before = viewModel.state.value

            assertTrue(viewModel.back(), "the press is taken")

            assertEquals(before, viewModel.state.value)
            backend.verifyGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, backend.patches.size)
            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
        }

    @Test
    fun backDuringTheClaimMeansNotNowAndTheLateAnswerChangesNothing() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { patchGate = CompletableDeferred() }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            runCurrent()

            assertTrue(viewModel.back())
            backend.patchGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertFalse(viewModel.state.value.busy)
            assertEquals(1, backend.patches.size)
        }

    @Test
    fun backOnTheUsernameStepMeansNotNowAndNeverReturnsToTheForm() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertTrue(viewModel.back())

            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertFalse(viewModel.back(), "on Done there is nothing left to go back to")
        }

    @Test
    fun backFromTheCodeStepBeforeTheAccountExistsReturnsToTheFormWithTheUsername() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")

            assertTrue(viewModel.back())

            assertEquals(SignInStage.EmailSignUp, viewModel.state.value.stage)
            assertEquals("ann_plays", viewModel.state.value.username)
            assertEquals(0, backend.profileRequests.size)
        }

    @Test
    fun saveThenNotNowWhileSaveRunsSendsOneChange() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            backend.patchGate = CompletableDeferred()
            viewModel.onUsernameChanged("fresh_name")

            viewModel.saveUsername()
            runCurrent()
            viewModel.saveUsername()
            viewModel.back()
            backend.patchGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(2, backend.patches.size, "the first claim and one Save")
            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
        }

    // Presses

    @Test
    fun doublePressesOnCreateConfirmAndSaveSendOneRequestEach() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = signUpForm(backend, "ann_plays")
            assertTrue(viewModel.signUp(PASSWORD))
            assertFalse(viewModel.signUp(PASSWORD), "the second press is taken as nothing")
            advanceUntilIdle()
            assertEquals(1, backend.count("/v1/auth/email/sign-up"))

            viewModel.confirmEmail(CODE)
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(1, backend.count("/v1/auth/email/verify"))
            assertEquals(1, backend.patches.size)

            viewModel.onUsernameChanged("fresh_name")
            viewModel.saveUsername()
            viewModel.saveUsername()
            advanceUntilIdle()
            assertEquals(2, backend.patches.size)
            assertEquals(1, backend.count("/v1/me/profile", "GET"))
        }

    // Other sign-in methods never claim

    @Test
    fun otherSignInMethodsNeverClaimEvenWhenTheyAnswerNewUserAfterAUsernameWasTyped() =
        runTest(dispatcher) {
            val password = SignUpBackend(dispatcher)
            val byPassword = signUpForm(password, "ann_plays")
            byPassword.signInWithPassword("a long enough passphrase")
            advanceUntilIdle()
            assertEquals(SignInStage.Done(newUser = true), byPassword.state.value.stage)

            val google = SignUpBackend(dispatcher)
            val byGoogle = signUpForm(google, "ann_plays")
            byGoogle.signInWith(NativeProvider.Google) { ProviderCredential("id-token") }
            advanceUntilIdle()
            assertEquals(SignInStage.Done(newUser = true), byGoogle.state.value.stage)

            for (backend in listOf(password, google)) {
                assertEquals(0, backend.profileRequests.size, "${backend.requests}")
            }
            assertTrue(listOf(byPassword, byGoogle).none { it.state.value.stage == SignInStage.ChooseUsername })
        }

    // The words and the privacy of the state

    @Test
    fun noPrintedFormOfTheStateNamesThePasswordTheAddressOrTheUsername() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = signUpForm(backend, "secret_handle")
            viewModel.signUp("hunter2-hunter2-hunter2")
            advanceUntilIdle()

            val printed = "${viewModel.state.value} ${viewModel.state.value.stage}"

            for (secret in listOf("hunter2", "secret_handle", "ann@example.com")) {
                assertFalse(secret in printed, "$secret in $printed")
            }
        }

    @Test
    fun signUpIsReportedOnceAtVerifyAndNeverByTheClaimSaveOrNotNow() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(listOf("sign_up" to mapOf("method" to "email")), backend.analytics.reported)

            viewModel.onUsernameChanged("fresh_name")
            viewModel.saveUsername()
            advanceUntilIdle()
            viewModel.back()

            assertEquals(listOf("sign_up" to mapOf("method" to "email")), backend.analytics.reported)
            assertFalse(
                "fresh_name" in backend.analytics.reported.toString() ||
                    "ann_plays" in backend.analytics.reported.toString(),
            )
        }

    @Test
    fun theSecondUsernameIsClaimedWhenTheAddressChangedFromTheCodeStep() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "first_name")
            viewModel.show(SignInStage.Options)
            viewModel.onEmailChanged("bob@example.com")
            viewModel.continueWithEmail()
            viewModel.show(SignInStage.EmailSignUp)
            viewModel.onUsernameChanged("second_name")
            viewModel.signUp(PASSWORD)
            advanceUntilIdle()

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals("""{"handle":"second_name"}""", backend.patches.single().body)
        }

    @Test
    fun anAnswerOfApi0260WithoutTheProfileFieldsWorksEndToEnd() =
        runTest(dispatcher) {
            // The verify answer of API 0.26.0 is the contract's TokenResponse with new_user, and /v1/me has no profile.
            val backend = SignUpBackend(dispatcher).apply { me = SignUpBackend.ME_0_26 }
            backend.verifyAnswer = {
                HttpStatusCode.OK to
                    """{"access_token":"tok-u1","expires_in":900,"session_id":"s","user_id":"u1","new_user":true}"""
            }
            val viewModel = codeStep(backend, "ann_plays")

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertEquals("ann_plays", (backend.repository.state.value as AuthState.SignedIn).label)

            // A later read of the account answers without the profile fields, so the name falls back to the address.
            val read = backend.repository.refreshAccount()
            assertTrue(read is AuthResult.Success, "$read")
            assertNull((read as AuthResult.Success).value.account.name)
        }
}
