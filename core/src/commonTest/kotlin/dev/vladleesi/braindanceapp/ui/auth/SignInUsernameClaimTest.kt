// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.StoredSession
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormProblem
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The claim of the username after the code: its answers, whose claim it is when the session changes, and the
 * username step that asks again.
 */
class SignInUsernameClaimTest : SignUpTestBase() {
    @Test
    fun theClaimRunsFromTheUsernameStepWhileBusyAndDoneComesOnlyAfterItsAnswer() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { patchGate = CompletableDeferred() }
            val viewModel = codeStep(backend, "ann_plays")
            val seen = recordStates(viewModel, backend)

            viewModel.confirmEmail(CODE)
            runCurrent()

            assertEquals(SignInStage.ChooseUsername, viewModel.state.value.stage)
            assertTrue(viewModel.state.value.busy, "the claim is on its way")
            assertEquals(1, backend.patches.size)
            assertTrue(
                seen.none {
                    it.first.stage is SignInStage.Done
                },
                "no Done before the answer: ${seen.map { it.first.stage }}",
            )
            assertTrue(
                seen.none { (state, account) ->
                    state.stage is SignInStage.ConfirmEmail && account is AuthState.SignedIn
                },
                "a signed-in person is never on the code step",
            )

            backend.patchGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertEquals(
                AuthState.SignedIn("u1", "ann_plays"),
                backend.repository.state.value,
                "the menu names it at once",
            )
        }

    @Test
    fun theNewNameIsKeptSoTheMenuShowsItWithoutAnotherRead() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals("ann_plays", (backend.repository.state.value as AuthState.SignedIn).label)
            assertEquals(0, backend.count("/v1/me"), "no account read was needed")
        }

    @Test
    fun theClaimIsNotAskedWhenTheAnswerSaysTheAccountIsNotNewOrSaysNothing() =
        runTest(dispatcher) {
            for (newUser in listOf(false, null)) {
                val backend = SignUpBackend(dispatcher).apply { verifyNewUser = newUser }
                val viewModel = codeStep(backend, "ann_plays")

                viewModel.confirmEmail(CODE)
                advanceUntilIdle()

                assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage, "$newUser")
                assertEquals(0, backend.profileRequests.size, "$newUser")
            }
        }

    @Test
    fun anExistingAddressLooksTheSameUntilTheCodeAndAWrongGuessIsJustAWrongCode() =
        runTest(dispatcher) {
            val fresh = SignUpBackend(dispatcher)
            val existing = SignUpBackend(dispatcher).apply { verifyNewUser = false }
            val afterStart = mutableListOf<Triple<SignInStage, SignInNotice?, AuthProblem?>>()
            for (backend in listOf(fresh, existing)) {
                val viewModel = signUpForm(backend, "ann_plays")
                viewModel.signUp(PASSWORD)
                advanceUntilIdle()
                afterStart +=
                    Triple(
                        viewModel.state.value.stage
                            .withoutKey(),
                        viewModel.state.value.notice,
                        viewModel.state.value.problem,
                    )

                backend.verifyAnswer = { HttpStatusCode.Unauthorized to SignUpBackend.error("invalid_code") }
                viewModel.confirmEmail("999999")
                advanceUntilIdle()

                assertEquals(AuthProblem.InvalidCode, viewModel.state.value.problem)
                assertIs<SignInStage.ConfirmEmail>(viewModel.state.value.stage, "never the username step")
                assertEquals(0, backend.profileRequests.size)
            }
            assertEquals(1, afterStart.toSet().size, "$afterStart")
        }

    @Test
    fun aWrongCodeThenTheRightOneClaimsOnce() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher)
            val viewModel = codeStep(backend, "ann_plays")
            backend.verifyAnswer = { HttpStatusCode.Unauthorized to SignUpBackend.error("invalid_code") }
            viewModel.confirmEmail("111111")
            advanceUntilIdle()
            assertEquals(0, backend.profileRequests.size)
            backend.verifyAnswer = null

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals(1, backend.patches.size)
            assertEquals(2, backend.count("/v1/auth/email/verify"))
        }

    @Test
    fun aLostVerifyAnswerIsANetworkProblemWithNoClaimAndTheNextTryClaimsOnce() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { verifyLost = true }
            val viewModel = codeStep(backend, "ann_plays")

            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals(AuthProblem.Network, viewModel.state.value.problem)
            assertIs<SignInStage.ConfirmEmail>(viewModel.state.value.stage)
            assertEquals(0, backend.profileRequests.size)

            backend.verifyLost = false
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            assertEquals(1, backend.patches.size)
            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
        }

    @Test
    fun aLostStartAnswerKeepsTheFormAndTheNameAndSendsNoClaim() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { startFails = true }
            val viewModel = signUpForm(backend, "ann_plays")

            assertTrue(viewModel.signUp(PASSWORD))
            advanceUntilIdle()

            assertEquals(AuthProblem.Network, viewModel.state.value.problem)
            assertEquals(SignInStage.EmailSignUp, viewModel.state.value.stage)
            assertEquals("ann_plays", viewModel.state.value.username)
            assertEquals(0, backend.profileRequests.size)
        }

    @Test
    fun everyWayTheClaimCanFailLeavesTheAccountOnTheUsernameStepWithTheRightWords() =
        runTest(dispatcher) {
            val cases =
                listOf(
                    ProfileOutcome(
                        HttpStatusCode.Conflict,
                        "handle_taken",
                        usernameProblem = ProfileFormProblem.UsernameTaken,
                    ),
                    ProfileOutcome(
                        HttpStatusCode.BadRequest,
                        "invalid_handle",
                        usernameProblem = ProfileFormProblem.UsernameTaken,
                    ),
                    ProfileOutcome(
                        HttpStatusCode.BadRequest,
                        "handle_required",
                        usernameProblem = ProfileFormProblem.UsernameTaken,
                    ),
                    ProfileOutcome(
                        HttpStatusCode.TooManyRequests,
                        "rate_limited",
                        problem = AuthProblem.TooManyAttempts(false, null),
                    ),
                    ProfileOutcome(HttpStatusCode.ServiceUnavailable, "unavailable", problem = AuthProblem.Unexpected),
                    ProfileOutcome(HttpStatusCode.InternalServerError, "internal", problem = AuthProblem.Unexpected),
                    ProfileOutcome(HttpStatusCode.Forbidden, "profile_hidden", problem = AuthProblem.Unexpected),
                    ProfileOutcome(HttpStatusCode.NotFound, "not_found", problem = AuthProblem.Unexpected),
                    ProfileOutcome(HttpStatusCode.OK, null, body = "not json", problem = AuthProblem.Unexpected),
                    ProfileOutcome(HttpStatusCode.OK, null, body = "{}", problem = AuthProblem.Unexpected),
                )
            for (case in cases) {
                val backend = SignUpBackend(dispatcher)
                // The client sends 502, 503 and 504 again, so such an answer comes each time.
                repeat(if (case.status!!.value in 502..504) RETRIED else 1) {
                    backend.patchAnswers += (case.status to (case.body ?: SignUpBackend.error(case.code!!)))
                }
                val viewModel = codeStep(backend, "ann_plays")

                viewModel.confirmEmail(CODE)
                advanceUntilIdle()

                val state = viewModel.state.value
                assertEquals(SignInStage.ChooseUsername, state.stage, "${case.status}")
                assertEquals(case.problem, state.problem, "${case.status}")
                assertEquals(case.usernameProblem, state.usernameProblem, "${case.status}")
                assertFalse(state.busy, "${case.status}")
                assertEquals("ann_plays", state.username, "the typed name stays")
                assertEquals("u1", (backend.repository.state.value as AuthState.SignedIn).userId, "still signed in")
                assertNull(
                    (backend.repository.state.value as AuthState.SignedIn).label,
                    "nothing was kept: ${case.status}",
                )
            }
        }

    @Test
    fun aClaimThatIsOfflineIsANetworkProblemAndOneAnsweredWithA401EndsTheSession() =
        runTest(dispatcher) {
            val offline = SignUpBackend(dispatcher).apply { lostPatchAnswers = LOST }
            val first = codeStep(offline, "ann_plays")
            first.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(SignInStage.ChooseUsername, first.state.value.stage)
            assertEquals(AuthProblem.Network, first.state.value.problem)

            val expired = SignUpBackend(dispatcher)
            expired.patchAnswers += (HttpStatusCode.Unauthorized to SignUpBackend.error("unauthorized"))
            val second = codeStep(expired, "ann_plays")
            second.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(SignInStage.Options, second.state.value.stage)
            assertEquals(AuthProblem.SessionEnded, second.state.value.problem)
        }

    @Test
    fun theTakenNameCanBeReplacedAndTheSecondNameIsTheOneSaved() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals(ProfileFormProblem.UsernameTaken, viewModel.state.value.usernameProblem)

            viewModel.onUsernameChanged("ann_plays_2")
            assertNull(viewModel.state.value.usernameProblem, "typing takes the reason back")
            viewModel.saveUsername()
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertEquals(
                listOf("PATCH", "GET", "PATCH"),
                backend.profileRequests.map { it.method },
                "the claim, then the read before Save, then the new name",
            )
            assertEquals("""{"handle":"ann_plays_2"}""", backend.patches.last().body)
            assertEquals("ann_plays_2", (backend.repository.state.value as AuthState.SignedIn).label)
        }

    @Test
    fun saveRefusesTheSameBadNamesWithoutAnyRequest() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            val before = backend.requests.size

            for ((typed, problem) in listOf(
                "" to ProfileFormProblem.UsernameRequired,
                "ab" to ProfileFormProblem.UsernameInvalid,
                "\u200Bann" to ProfileFormProblem.UsernameInvalid,
                "x".repeat(31) to ProfileFormProblem.UsernameInvalid,
            )) {
                viewModel.onUsernameChanged(typed)
                viewModel.saveUsername()
                advanceUntilIdle()
                assertEquals(problem, viewModel.state.value.usernameProblem, typed.take(10))
                assertEquals(SignInStage.ChooseUsername, viewModel.state.value.stage)
            }
            assertEquals(before, backend.requests.size)
        }

    /** The form passed the name and the code was asked for, so only the claim can still refuse what was typed since. */
    @Test
    fun aNameChangedToABadOneWhileTheCodeWasOnItsWayIsRefusedOnTheUsernameStep() =
        runTest(dispatcher) {
            for ((typed, problem) in listOf(
                "" to ProfileFormProblem.UsernameRequired,
                "ab" to ProfileFormProblem.UsernameInvalid,
                // Too long, though what is kept of it would pass once its spaces are trimmed.
                "ann_plays".padEnd(300) to ProfileFormProblem.UsernameInvalid,
            )) {
                val case = typed.take(10)
                val backend = SignUpBackend(dispatcher)
                val viewModel = signUpForm(backend, "ann_plays")
                assertTrue(viewModel.signUp(PASSWORD))
                viewModel.onUsernameChanged(typed)
                advanceUntilIdle()

                viewModel.confirmEmail(CODE)
                advanceUntilIdle()

                assertEquals(SignInStage.ChooseUsername, viewModel.state.value.stage, case)
                assertEquals(problem, viewModel.state.value.usernameProblem, case)
                assertNull(viewModel.state.value.problem, case)
                assertFalse(viewModel.state.value.busy, case)
                assertEquals(0, backend.profileRequests.size, "nothing was claimed: $case")
                assertIs<AuthState.SignedIn>(backend.repository.state.value, "the account stays: $case")

                viewModel.onUsernameChanged("ann_plays_2")
                viewModel.saveUsername()
                advanceUntilIdle()

                assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage, case)
                assertEquals("ann_plays_2", backend.handle, case)
            }
        }

    @Test
    fun aClaimStoredWhoseAnswerWasLostIsNotSentAgainAndAnotherNameTypedSinceIs() =
        runTest(dispatcher) {
            for ((second, changes) in listOf("ann_plays" to 0, "Ann_Plays" to 0, "other_name" to 1)) {
                val backend = SignUpBackend(dispatcher).apply { lostPatchAnswers = LOST }
                val viewModel = codeStep(backend, "ann_plays")
                viewModel.confirmEmail(CODE)
                advanceUntilIdle()
                assertEquals(AuthProblem.Network, viewModel.state.value.problem)
                assertEquals("ann_plays", backend.handle, "the backend kept it")
                val sent = backend.patches.size

                backend.lostPatchAnswers = 0
                viewModel.onUsernameChanged(second)
                viewModel.saveUsername()
                advanceUntilIdle()

                assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage, second)
                val kept = if (changes == 0) "ann_plays" else second
                assertEquals(sent + changes, backend.patches.size, second)
                assertEquals(kept, backend.handle)
                assertEquals(kept, (backend.repository.state.value as AuthState.SignedIn).label)
            }
        }

    @Test
    fun saveStaysOnTheStepWhenTheProfileCannotBeRead() =
        runTest(dispatcher) {
            val cases =
                listOf(
                    (HttpStatusCode.ServiceUnavailable to SignUpBackend.error("unavailable")) to AuthProblem.Unexpected,
                    (HttpStatusCode.TooManyRequests to SignUpBackend.error("rate_limited")) to
                        AuthProblem.TooManyAttempts(false, null),
                )
            for ((answer, expected) in cases) {
                val backend = SignUpBackend(dispatcher).apply { lostPatchAnswers = LOST }
                val viewModel = codeStep(backend, "ann_plays")
                viewModel.confirmEmail(CODE)
                advanceUntilIdle()
                backend.getAnswer = answer
                val sent = backend.patches.size

                viewModel.saveUsername()
                advanceUntilIdle()

                assertEquals(SignInStage.ChooseUsername, viewModel.state.value.stage, "${answer.first}")
                assertEquals(expected, viewModel.state.value.problem, "${answer.first}")
                assertEquals(sent, backend.patches.size, "no change after a failed read")
            }
            val offline = SignUpBackend(dispatcher).apply { lostPatchAnswers = LOST }
            val viewModel = codeStep(offline, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            offline.getLost = true
            val sent = offline.patches.size
            viewModel.saveUsername()
            advanceUntilIdle()
            assertEquals(AuthProblem.Network, viewModel.state.value.problem)
            assertEquals(sent, offline.patches.size)

            offline.getLost = false
            offline.getAnswer = HttpStatusCode.Unauthorized to SignUpBackend.error("unauthorized")
            viewModel.saveUsername()
            advanceUntilIdle()
            assertEquals(SignInStage.Options, viewModel.state.value.stage, "a 401 on Save ends the session")
            assertEquals(AuthProblem.SessionEnded, viewModel.state.value.problem)
        }

    // Whose claim it is

    @Test
    fun anotherAccountSigningInWhileTheClaimIsOnItsWayDropsTheAnswer() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { patchGate = CompletableDeferred() }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            runCurrent()
            assertEquals(1, backend.patches.size)

            backend.session.signedIn(TokenResponse("tok-u2", 900, null, "s2", "u2"))
            backend.patchGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, backend.patches.size, "no second request, and none with the other token")
            assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage)
            assertEquals(AuthState.SignedIn("u2", null), backend.repository.state.value, "the answer named nobody here")
        }

    @Test
    fun aClaimSentAgainAfterAServerErrorNeverUsesTheTokenOfAnotherAccount() =
        runTest(dispatcher) {
            for (next in listOf("another account", "nobody")) {
                val backend = SignUpBackend(dispatcher)
                backend.patchAnswers += HttpStatusCode.ServiceUnavailable to SignUpBackend.error("unavailable")
                val viewModel = codeStep(backend, "ann_plays")
                viewModel.confirmEmail(CODE)
                runCurrent()
                assertEquals(listOf<String?>("Bearer tok-u1"), backend.patches.map { it.authorization }, next)

                // The client waits before it sends the claim again. The account changes in that time.
                backend.session.signedOut()
                if (next == "another account") {
                    backend.session.signedIn(TokenResponse("tok-u2", 900, null, "s2", "u2"))
                }
                advanceUntilIdle()

                assertEquals(listOf("Bearer tok-u1", null), backend.patches.map { it.authorization }, next)
                assertEquals(null, backend.handle, "$next got the username")
                if (next == "another account") {
                    assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage)
                    assertEquals(AuthState.SignedIn("u2", null), backend.repository.state.value, "u2 stays signed in")
                } else {
                    assertEquals(AuthProblem.SessionEnded, viewModel.state.value.problem)
                }
            }
        }

    @Test
    fun anotherAccountSigningInDuringTheReadBeforeSaveSendsNoRename() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            backend.getGate = CompletableDeferred()
            viewModel.onUsernameChanged("fresh_name")
            viewModel.saveUsername()
            runCurrent()

            backend.session.signedIn(TokenResponse("tok-u2", 900, null, "s2", "u2"))
            backend.getGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, backend.patches.size, "only the first claim")
            assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage)
        }

    @Test
    fun anotherAccountSigningInDuringTheReadIsNotShownAsTheNewOneWhenTheNameIsAlreadySaved() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { lostPatchAnswers = LOST }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            assertEquals("ann_plays", backend.handle, "the claim was stored, and its answer lost")
            backend.getGate = CompletableDeferred()
            viewModel.saveUsername()
            runCurrent()

            backend.session.signedIn(TokenResponse("tok-u2", 900, null, "s2", "u2"))
            backend.getGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage)
            assertEquals(AuthState.SignedIn("u2", null), backend.repository.state.value)
        }

    @Test
    fun aDeviceThatCannotKeepTheNameDoesNotUndoTheClaim() =
        runTest(dispatcher) {
            val store =
                object : MemoryTokenStore() {
                    var isLocked = false

                    override suspend fun write(session: StoredSession) {
                        if (isLocked) error("The keychain is locked")
                        super.write(session)
                    }
                }
            val backend = SignUpBackend(dispatcher, store).apply { patchGate = CompletableDeferred() }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            runCurrent()

            store.isLocked = true
            backend.patchGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = true), viewModel.state.value.stage)
            assertNull(viewModel.state.value.problem)
            assertEquals("ann_plays", backend.handle)
        }

    @Test
    fun theSessionEndingDuringTheClaimGoesBackToTheOptionsAndKeepsNothing() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { patchGate = CompletableDeferred() }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            runCurrent()

            backend.session.signedOut()
            backend.patchGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertEquals(AuthProblem.SessionEnded, viewModel.state.value.problem)
            assertEquals(AuthState.SignedOut, backend.repository.state.value)
            assertEquals(1, backend.patches.size)
        }

    @Test
    fun aSignOutOnTheUsernameStepSendsNoRequestWithoutAToken() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            val before = backend.requests.size

            backend.session.signedOut()
            advanceUntilIdle()
            viewModel.saveUsername()
            advanceUntilIdle()

            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertEquals(AuthProblem.SessionEnded, viewModel.state.value.problem)
            assertTrue(
                backend.requests.drop(before).none { it.path == "/v1/me/profile" },
                "${backend.requests.drop(before)}",
            )
            assertTrue(backend.requests.all { it.path != "/v1/me/profile" || it.authorization != null })
        }

    @Test
    fun aSignOutInTheMomentOfSaveSendsNothing() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            val before = backend.profileRequests.size

            viewModel.saveUsername()
            backend.session.signedOut()
            advanceUntilIdle()

            assertEquals(before, backend.profileRequests.size, "${backend.requests}")
            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertEquals(AuthProblem.SessionEnded, viewModel.state.value.problem)
        }

    @Test
    fun aSignOutDuringTheReadBeforeSaveSendsNoRename() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()
            backend.getGate = CompletableDeferred()
            viewModel.onUsernameChanged("fresh_name")
            viewModel.saveUsername()
            runCurrent()

            backend.session.signedOut()
            backend.getGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, backend.patches.size)
            assertEquals(SignInStage.Options, viewModel.state.value.stage)
        }

    @Test
    fun anotherAccountSigningInWhileTheUsernameStepIsOpenEndsTheScreen() =
        runTest(dispatcher) {
            val backend = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val viewModel = codeStep(backend, "ann_plays")
            viewModel.confirmEmail(CODE)
            advanceUntilIdle()

            backend.session.signedIn(TokenResponse("tok-u2", 900, null, "s2", "u2"))
            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage)
        }

    @Test
    fun theAccountReadingItselfWithANewLabelNeverClosesTheUsernameStepInEitherOrder() =
        runTest(dispatcher) {
            // The label lands after the refusal.
            val after = SignUpBackend(dispatcher).apply { taken += "ann_plays" }
            val late = codeStep(after, "ann_plays")
            late.confirmEmail(CODE)
            advanceUntilIdle()
            after.repository.profileSaved("u1", "Ann", null)
            advanceUntilIdle()
            assertEquals(SignInStage.ChooseUsername, late.state.value.stage)
            assertEquals("ann_plays", late.state.value.username)
            assertEquals(ProfileFormProblem.UsernameTaken, late.state.value.usernameProblem)

            // The label lands while the claim is on its way.
            val during =
                SignUpBackend(dispatcher).apply {
                    taken += "ann_plays"
                    patchGate = CompletableDeferred()
                }
            val early = codeStep(during, "ann_plays")
            early.confirmEmail(CODE)
            runCurrent()
            during.repository.profileSaved("u1", "Ann", null)
            during.patchGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(SignInStage.ChooseUsername, early.state.value.stage)
            assertEquals("ann_plays", early.state.value.username)
            assertEquals(ProfileFormProblem.UsernameTaken, early.state.value.usernameProblem)
        }
}
