// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormProblem
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The sign-up form's username and the requests of a sign-up: what is asked in what order, what the form accepts and
 * refuses before any request, and that nothing about the name travels before the code is accepted.
 */
class SignInUsernameFormTest : SignUpTestBase() {
    @Test
    fun theWholeJourneyAsksInOrderAndSendsExactBodies() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = signUpForm(backend, "Ann_Plays")

            assertTrue(viewModel.signUp(PASSWORD))
            advanceUntilIdle()
            assertEquals(listOf("POST /v1/auth/email/sign-up"), backend.requests.map { "$it" })
            val confirm = assertIs<SignInStage.ConfirmEmail>(viewModel.state.value.stage)
            val signUpKey = confirm.signUpKey
            assertEquals(
                """{"email":"ann@example.com","password":"$PASSWORD","sign_up_key":"$signUpKey"}""",
                backend.requests.single().body,
            )
            assertEquals(SignInStage.ConfirmEmail("ann@example.com", PASSWORD, signUpKey), confirm)
            assertEquals(SignInNotice.CodeSent, viewModel.state.value.notice)

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals(
                listOf("POST /v1/auth/email/sign-up", "POST /v1/auth/email/verify", "PATCH /v1/me/profile"),
                backend.requests.map { "$it" },
            )
            assertEquals(
                """{"handle":"Ann_Plays"}""",
                backend.patches.single().body,
                "the case is kept, nothing else goes",
            )
            assertEquals("Bearer tok-u1", backend.patches.single().authorization)
            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertFalse(viewModel.state.value.busy)
        }

    @Test
    fun theStartAndTheResendCarryOnlyTheAddressThePasswordAndTheFlowsKeyWithNoNameAtAll() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = signUpForm(backend, "ann_plays")
            viewModel.signUp(PASSWORD)
            advanceUntilIdle()
            advanceTimeBy60Seconds()

            viewModel.resendCode()
            advanceUntilIdle()

            val signUpKey = assertIs<SignInStage.ConfirmEmail>(viewModel.state.value.stage).signUpKey
            val bodies = backend.bodies("/v1/auth/email/sign-up")
            assertEquals(2, bodies.size)
            bodies.forEach { body ->
                assertEquals("""{"email":"ann@example.com","password":"$PASSWORD","sign_up_key":"$signUpKey"}""", body)
                assertFalse(
                    "display_name" in body.orEmpty() || "ann_plays" in body.orEmpty() || "handle" in body.orEmpty(),
                )
            }
            assertEquals("ann_plays", viewModel.state.value.username, "a new code keeps the username")
            assertEquals(0, backend.profileRequests.size)
        }

    @Test
    fun nothingTouchesTheProfileBeforeTheCodeIsAccepted() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = signUpForm(backend, "ann_plays")

            viewModel.signUp(PASSWORD)
            advanceUntilIdle()

            assertEquals(0, backend.profileRequests.size)
            viewModel.confirmEmail("000000")
            backend.verifyAnswer = { HttpStatusCode.Unauthorized to SignUpBackend.error("invalid_code") }
            advanceUntilIdle()
            assertEquals(0, backend.profileRequests.size, "a wrong code claims nothing")
        }

    @Test
    fun takenReservedAndFreeNamesLookTheSameBeforeTheAccountExists() =
        runTest(dispatcher) {
            val screens = mutableListOf<Triple<SignInStage, AuthProblem?, ProfileFormProblem?>>()
            val sequences = mutableListOf<List<String>>()
            for (name in listOf("free_name", "taken_name", "braindance_official", "settings")) {
                val backend =
                    SignUpBackend(dispatcher).apply {
                        taken +=
                            listOf("taken_name", "braindance_official", "settings")
                    }
                val viewModel = signUpForm(backend, name)

                viewModel.signUp(PASSWORD)
                advanceUntilIdle()

                val state = viewModel.state.value
                screens += Triple(state.stage.withoutKey(), state.problem, state.usernameProblem)
                sequences += backend.requests.map { "$it" }
            }
            assertEquals(1, screens.toSet().size, "$screens")
            assertEquals(1, sequences.toSet().size, "$sequences")
            assertEquals(
                listOf("POST /v1/auth/email/sign-up"),
                sequences.first(),
                "no profile read, no availability check",
            )
        }

    // What the form accepts

    @Test
    fun theFormRefusesWhatTheProfileRulesRefuseAndSendsNothing() =
        runTest(dispatcher) {
            val refused =
                mapOf(
                    "" to ProfileFormProblem.UsernameRequired,
                    "   " to ProfileFormProblem.UsernameRequired,
                    "\n" to ProfileFormProblem.UsernameRequired,
                    "ab" to ProfileFormProblem.UsernameInvalid,
                    "a".repeat(31) to ProfileFormProblem.UsernameInvalid,
                    "a".repeat(100_000) to ProfileFormProblem.UsernameInvalid,
                    " " + "a".repeat(30) + "xxxxxx".repeat(100) to ProfileFormProblem.UsernameInvalid,
                    // Cut in the spaces, it would read as the good name "ann".
                    "ann" + " ".repeat(300) + "x" to ProfileFormProblem.UsernameInvalid,
                    "@ann_plays" to ProfileFormProblem.UsernameInvalid,
                    "ann plays" to ProfileFormProblem.UsernameInvalid,
                    "ann\nplays" to ProfileFormProblem.UsernameInvalid,
                    "ann-plays" to ProfileFormProblem.UsernameInvalid,
                    "\u0430nn_plays" to ProfileFormProblem.UsernameInvalid,
                    "\uFF41\uFF4E\uFF4E_plays" to ProfileFormProblem.UsernameInvalid,
                    "ann\u200B_plays" to ProfileFormProblem.UsernameInvalid,
                    "\u200Bann_plays" to ProfileFormProblem.UsernameInvalid,
                    "\uFEFFann_plays" to ProfileFormProblem.UsernameInvalid,
                    "ann_plays\u202E" to ProfileFormProblem.UsernameInvalid,
                    "\u2066ann_plays" to ProfileFormProblem.UsernameInvalid,
                    "\u200Fann_plays" to ProfileFormProblem.UsernameInvalid,
                    "ann_\uD800" to ProfileFormProblem.UsernameInvalid,
                    "ann_\uDC00plays" to ProfileFormProblem.UsernameInvalid,
                    "ann_\uD83C\uDFAE" to ProfileFormProblem.UsernameInvalid,
                    "\u00E9\u00E9\u00E9" to ProfileFormProblem.UsernameInvalid,
                )
            refused.forEach { (typed, problem) ->
                val backend = SignUpBackend(dispatcher)
                val viewModel = signUpForm(backend, typed)

                assertFalse(viewModel.signUp(PASSWORD), "refused: ${typed.length} characters")
                advanceUntilIdle()

                assertEquals(problem, viewModel.state.value.usernameProblem, "${typed.take(40)}")
                assertEquals(SignInStage.EmailSignUp, viewModel.state.value.stage)
                assertFalse(viewModel.state.value.busy)
                assertEquals(emptyList(), backend.requests, "no request for ${typed.take(40)}")
            }
        }

    @Test
    fun theFormAcceptsTheLimitsAndTrimsTheEnds() =
        runTest(dispatcher) {
            val accepted =
                mapOf(
                    "abc" to "abc",
                    "a".repeat(30) to "a".repeat(30),
                    "  ann_plays  " to "ann_plays",
                    "ANN_Plays_99" to "ANN_Plays_99",
                    "_" + "_".repeat(2) to "___",
                )
            accepted.forEach { (typed, sent) ->
                val backend = SignUpBackend(dispatcher)
                val viewModel = signUpForm(backend, typed)
                assertTrue(viewModel.signUp(PASSWORD), typed)
                advanceUntilIdle()
                viewModel.confirmEmail(CODE)
                advanceUntilIdle()

                assertEquals("""{"handle":"$sent"}""", backend.patches.single().body, typed)
            }
        }

    @Test
    fun aTextTooLongIsNeverClaimedAsItsFirstThirtyCharacters() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = signUpForm(backend, "a".repeat(31))
            assertFalse(viewModel.signUp(PASSWORD))
            assertEquals(ProfileFormProblem.UsernameInvalid, viewModel.state.value.usernameProblem)

            viewModel.onUsernameChanged("b".repeat(100_000))
            assertFalse(viewModel.signUp(PASSWORD))
            assertEquals(ProfileFormProblem.UsernameInvalid, viewModel.state.value.usernameProblem)
            assertTrue(viewModel.state.value.username.length < 1_000, "memory is bounded")

            viewModel.onUsernameChanged("ok_name")
            assertTrue(viewModel.signUp(PASSWORD), "the next text counts, not the one before")
            advanceUntilIdle()
            assertEquals(1, backend.count("/v1/auth/email/sign-up"))
        }

    @Test
    fun typingTakesBackTheReasonAndAHugePasteStaysBounded() =
        runTest(dispatcher) {
            val viewModel = signUpForm(SignUpBackend(dispatcher), "")
            viewModel.signUp(PASSWORD)
            assertEquals(ProfileFormProblem.UsernameRequired, viewModel.state.value.usernameProblem)

            viewModel.onUsernameChanged("a")

            assertNull(viewModel.state.value.usernameProblem)
            assertEquals("a", viewModel.state.value.username)
        }

    @Test
    fun aRefusedUsernameLeavesAnEarlierPasswordProblemAloneAndNamesTheUsernameFirst() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { startStatus = HttpStatusCode.UnprocessableEntity }
            val viewModel = signUpForm(backend, "ann_plays")
            viewModel.signUp(PASSWORD)
            advanceUntilIdle()
            val problem = viewModel.state.value.problem
            assertTrue(problem != null, "the backend refused the password")

            viewModel.onUsernameChanged("")
            assertFalse(viewModel.signUp(PASSWORD))

            assertEquals(problem, viewModel.state.value.problem)
            assertEquals(ProfileFormProblem.UsernameRequired, viewModel.state.value.usernameProblem)
        }
}
