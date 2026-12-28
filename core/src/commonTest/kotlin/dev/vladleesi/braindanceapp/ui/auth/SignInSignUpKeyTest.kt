// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The key of a sign-up flow: made once per flow, sent with the start, every resend, and the verify, kept in memory
 * only, and never reused for another flow, so the backend can keep a code apart from every other start.
 */
class SignInSignUpKeyTest : SignUpTestBase() {
    @Test
    fun oneKeyPerFlowGoesWithTheStartEveryResendAndTheVerify() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")
            advanceTimeBy60Seconds()
            viewModel.resendCode()
            advanceUntilIdle()
            advanceTimeBy60Seconds()
            viewModel.resendCode()
            advanceUntilIdle()

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            val starts = keys(backend, START)
            val verifies = keys(backend, VERIFY)
            assertEquals(3, starts.size, "the start and two resends")
            assertEquals(1, verifies.size)
            assertEquals(1, (starts + verifies).toSet().size, "one key for all four requests")
            assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(starts.first()), "43 base64url characters")
            assertEquals(
                """{"email":"ann@example.com","code":"$CODE","sign_up_key":"${verifies.single()}"}""",
                backend.bodies(VERIFY).single(),
            )
        }

    @Test
    fun aNewFlowGetsANewKeyAndItsVerifyUsesIt() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")
            assertTrue(viewModel.back())

            assertTrue(viewModel.signUp(PASSWORD))
            advanceUntilIdle()
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            val (first, second) = keys(backend, START)
            assertNotEquals(first, second, "going back to the form and starting again is a new flow")
            assertEquals(listOf(second), keys(backend, VERIFY), "the verify of the new flow sends the new key")
        }

    @Test
    fun anotherAddressGetsANewKey() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { startFails = true }
            val viewModel = signUpForm(backend, "ann_plays")
            viewModel.signUp(PASSWORD)
            advanceUntilIdle()
            viewModel.onEmailChanged("bob@example.com")
            backend.startFails = false

            viewModel.signUp(PASSWORD)
            advanceUntilIdle()

            val (first, second) = keys(backend, START)
            assertNotEquals(first, second)
        }

    @Test
    fun aStartRepeatedAfterATimeoutKeepsTheKeyAndSoDoesAVerify() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { startFails = true }
            val viewModel = signUpForm(backend, "ann_plays")
            viewModel.signUp(PASSWORD)
            advanceUntilIdle()
            assertEquals(AuthProblem.Network, viewModel.state.value.problem)
            backend.startFails = false

            viewModel.signUp(PASSWORD)
            advanceUntilIdle()
            backend.verifyLost = true
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(AuthProblem.Network, viewModel.state.value.problem)
            backend.verifyLost = false
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            val starts = keys(backend, START)
            assertEquals(2, starts.size, "the first start timed out, the second was answered")
            assertEquals(1, starts.toSet().size, "the retry replaces the first code in the same slot")
            assertEquals(listOf(starts.first(), starts.first()), keys(backend, VERIFY))
        }

    @Test
    fun aWrongCodeKeepsTheKeyForTheNextTry() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            backend.verifyAnswer = { HttpStatusCode.Unauthorized to SignUpBackend.error("invalid_email_code") }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail("000000")
            advanceUntilIdle()
            assertEquals(AuthProblem.InvalidCode, viewModel.state.value.problem)
            backend.verifyAnswer = null

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            val verifies = keys(backend, VERIFY)
            assertEquals(2, verifies.size)
            assertEquals(1, (verifies + keys(backend, START)).toSet().size)
        }

    @Test
    fun leavingTheFormEndsAStartThatWasNeverAnswered() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { startFails = true }
            val viewModel = signUpForm(backend, "ann_plays")
            viewModel.signUp(PASSWORD)
            advanceUntilIdle()
            assertTrue(viewModel.back())
            viewModel.show(SignInStage.EmailSignUp)
            backend.startFails = false

            viewModel.signUp(PASSWORD)
            advanceUntilIdle()

            val (first, second) = keys(backend, START)
            assertNotEquals(first, second)
        }

    @Test
    fun theKeyIsGoneFromTheStateOnceTheAccountExists() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")
            val signUpKey = keys(backend, START).single()

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertFalse(signUpKey in viewModel.state.value.toString())
        }

    @Test
    fun theKeyNeverShowsInTheStateOrItsReport() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")
            val signUpKey = keys(backend, START).single()

            assertFalse(signUpKey in viewModel.state.value.toString())
            assertFalse(
                signUpKey in
                    viewModel.state.value.stage
                        .toString(),
            )
            assertTrue(backend.requests.none { signUpKey in it.address || signUpKey in it.path })
            assertTrue(backend.requests.none { signUpKey in "$it" })
        }

    /** The `sign_up_key` of every request to [path], in order. A request without one fails the test. */
    private fun keys(
        backend: SignUpBackend,
        path: String,
    ): List<String> =
        backend.bodies(path).map { body ->
            val fields = Json.parseToJsonElement(assertNotNull(body)).jsonObject
            assertNotNull(fields["sign_up_key"], "no sign_up_key in $path").jsonPrimitive.content
        }

    private companion object {
        const val START = "/v1/auth/email/sign-up"
        const val VERIFY = "/v1/auth/email/verify"
    }
}
