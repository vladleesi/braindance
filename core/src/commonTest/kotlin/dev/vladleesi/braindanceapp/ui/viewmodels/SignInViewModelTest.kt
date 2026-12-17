// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod.RecoveryCode as Recovery

class SignInViewModelTest : ViewModelTest() {
    @Test
    fun comingBackFromAProviderTurnsTheCookieIntoASession() =
        runTest(dispatcher) {
            val viewModel = viewModel(BrowserAuthReturn.Completed, refresh = TOKENS to HttpStatusCode.OK)
            assertEquals(SignInStage.Completing, viewModel.state.value.stage)

            advanceUntilIdle()

            assertEquals(SignInStage.Done(newUser = false), viewModel.state.value.stage)
        }

    @Test
    fun comingBackWithoutACookieSessionOffersTheOptionsAgainWithAReason() =
        runTest(dispatcher) {
            val viewModel = viewModel(BrowserAuthReturn.Completed, refresh = ERROR to HttpStatusCode.Unauthorized)

            advanceUntilIdle()

            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertEquals(AuthProblem.Expired, viewModel.state.value.problem)
        }

    @Test
    fun aProviderErrorShowsOnTheOptionsStep() =
        runTest(dispatcher) {
            val viewModel = viewModel(BrowserAuthReturn.Failed(AuthProblem.Unavailable))

            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertEquals(AuthProblem.Unavailable, viewModel.state.value.problem)
        }

    @Test
    fun turningTheProviderDownIsNotReportedAsAnError() =
        runTest(dispatcher) {
            val viewModel = viewModel(BrowserAuthReturn.Failed(AuthProblem.Cancelled))

            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertNull(viewModel.state.value.problem)
        }

    @Test
    fun anImplausibleAddressIsCaughtBeforeAnyRequest() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls = calls)
            for (typo in listOf(
                "",
                "   ",
                "you",
                "you@example",
                "@example.com",
                "you@@example.com",
                "a b@example.com",
            )) {
                viewModel.onEmailChanged(typo)
                viewModel.continueWithEmail()
                advanceUntilIdle()
                assertEquals(SignInStage.Options, viewModel.state.value.stage, "'$typo' stays on the first step")
                assertEquals(AuthProblem.InvalidEmail, viewModel.state.value.problem, "'$typo'")
            }
            assertEquals(emptyList(), calls, "nothing is asked of the backend, so nothing is revealed either")
        }

    @Test
    fun aPlausibleAddressMovesOnToThePasswordWithoutAskingWhetherItHasAnAccount() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls = calls)
            viewModel.onEmailChanged("  you@example.com ")

            viewModel.continueWithEmail()
            advanceUntilIdle()

            assertEquals(SignInStage.EmailSignIn, viewModel.state.value.stage)
            assertEquals("you@example.com", viewModel.state.value.email, "trimmed")
            assertNull(viewModel.state.value.problem)
            assertEquals(emptyList(), calls)
        }

    @Test
    fun typingClearsTheMessageAboutThePreviousTry() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.continueWithEmail()
            assertEquals(AuthProblem.InvalidEmail, viewModel.state.value.problem)

            viewModel.onEmailChanged("y")

            assertNull(viewModel.state.value.problem)
        }

    @Test
    fun aHugePastedAddressIsCutAtTheLongestAddress() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.onEmailChanged("a".repeat(MAX_EMAIL_LENGTH * 4))

            assertEquals(MAX_EMAIL_LENGTH, viewModel.state.value.email.length)
        }

    @Test
    fun aNewCodeCanBeAskedForOnlyAfterTheWait() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = viewModel(calls = calls, routes = mapOf(SIGN_UP to (SENT to HttpStatusCode.OK)))
            viewModel.onEmailChanged("you@example.com")
            viewModel.signUp("a long enough passphrase", null)
            runCurrent()
            assertEquals(60, viewModel.state.value.resendSeconds)

            viewModel.resendCode()
            runCurrent()
            assertEquals(1, calls.count { it == SIGN_UP }, "too early: no second code")

            advanceTimeBy(30_001)
            assertEquals(30, viewModel.state.value.resendSeconds)

            advanceTimeBy(30_000)
            runCurrent()
            assertEquals(0, viewModel.state.value.resendSeconds)
            viewModel.resendCode()
            runCurrent()
            assertEquals(2, calls.count { it == SIGN_UP })
            assertEquals(60, viewModel.state.value.resendSeconds, "and the wait starts again")
        }

    @Test
    fun goingBackStopsTheCountdown() =
        runTest(dispatcher) {
            val viewModel = viewModel(routes = mapOf(SIGN_UP to (SENT to HttpStatusCode.OK)))
            viewModel.onEmailChanged("you@example.com")
            viewModel.signUp("a long enough passphrase", null)
            runCurrent()

            viewModel.back()
            advanceTimeBy(120_000)

            assertEquals(0, viewModel.state.value.resendSeconds)
            assertEquals(SignInStage.EmailSignUp, viewModel.state.value.stage)
        }

    @Test
    fun theBrowserIsSentToAProviderPage() =
        runTest(dispatcher) {
            val sent = mutableListOf<String>()
            val page = "https://accounts.google.com/o/oauth2/v2/auth?x=1"
            val viewModel = viewModel(routes = mapOf(START to (startAnswer(page) to HttpStatusCode.OK)))

            viewModel.signInInBrowser(NativeProvider.Google, "/sign-in?complete=1") { sent += it }
            advanceUntilIdle()

            assertEquals(listOf(page), sent)
        }

    @Test
    fun backFromTheProviderPageShownFromTheBrowserCacheTakesActionsAgain() =
        runTest(dispatcher) {
            val page = "https://accounts.google.com/o/oauth2/v2/auth?x=1"
            val viewModel = viewModel(routes = mapOf(START to (startAnswer(page) to HttpStatusCode.OK)))
            viewModel.signInInBrowser(NativeProvider.Google, "/sign-in?complete=1") {}
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.busy, "the page is on its way")

            viewModel.pageRestored()

            assertFalse(viewModel.state.value.busy, "it never left, so every button works again")
            val sent = mutableListOf<String>()
            viewModel.signInInBrowser(NativeProvider.Google, "/sign-in?complete=1") { sent += it }
            advanceUntilIdle()
            assertEquals(listOf(page), sent)
        }

    @Test
    fun aBackendAnswerNamingAnotherSiteIsNeverFollowed() =
        runTest(dispatcher) {
            val sent = mutableListOf<String>()
            for (evil in listOf("https://evil.example/login", "http://accounts.google.com/", "javascript:alert(1)")) {
                val viewModel = viewModel(routes = mapOf(START to (startAnswer(evil) to HttpStatusCode.OK)))

                viewModel.signInInBrowser(NativeProvider.Google, "/sign-in?complete=1") { sent += it }
                advanceUntilIdle()

                assertEquals(AuthProblem.Unexpected, viewModel.state.value.problem, evil)
                assertEquals(false, viewModel.state.value.busy, evil)
            }
            assertEquals(emptyList(), sent)
        }

    @Test
    fun closingThePasskeyDialogLeavesTheOptionsReady() =
        runTest(dispatcher) {
            val options = """{"request_id":"r","public_key":{"challenge":"AAAA"}}"""
            val viewModel = viewModel(routes = mapOf("/v1/auth/passkey/options" to (options to HttpStatusCode.OK)))

            viewModel.signInWithPasskey { throw AuthException(AuthProblem.Cancelled) }
            advanceUntilIdle()

            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertFalse(viewModel.state.value.busy, "every button works again")
            assertNull(viewModel.state.value.problem)

            viewModel.signInWithPasskey { throw AuthException(AuthProblem.PasskeyRejected) }
            advanceUntilIdle()
            assertFalse(viewModel.state.value.busy, "a second try runs")
            assertEquals(AuthProblem.PasskeyRejected, viewModel.state.value.problem)
        }

    @Test
    fun aGoogleSheetThatFailedOnTheDeviceShowsItsProblemAndLeavesTheOptionsReady() =
        runTest(dispatcher) {
            val viewModel = viewModel(routes = mapOf(NONCE_PATH to (NONCE to HttpStatusCode.OK)))

            viewModel.signInWith(
                NativeProvider.Google,
            ) { throw AuthException(AuthProblem.GoogleFailed("NoCredential")) }
            advanceUntilIdle()

            assertEquals(AuthProblem.GoogleFailed("NoCredential"), viewModel.state.value.problem)
            assertEquals(SignInStage.Options, viewModel.state.value.stage)
            assertFalse(viewModel.state.value.busy, "every button works again")
        }

    @Test
    fun aGoogleSheetClosedOnAndroidShowsTheClosedProblemButACancelStaysSilent() =
        runTest(dispatcher) {
            val viewModel = viewModel(routes = mapOf(NONCE_PATH to (NONCE to HttpStatusCode.OK)))

            viewModel.signInWith(NativeProvider.Google) { throw AuthException(AuthProblem.GoogleClosed) }
            advanceUntilIdle()
            assertEquals(AuthProblem.GoogleClosed, viewModel.state.value.problem)

            viewModel.signInWith(NativeProvider.Google) { throw AuthException(AuthProblem.Cancelled) }
            advanceUntilIdle()
            assertNull(viewModel.state.value.problem, "a close the platform reports as the person's own stays silent")
        }

    @Test
    fun theBrowserReturnShowsExactlyTheMethodsTheAddressNamed() =
        runTest(dispatcher) {
            val twoOnly =
                viewModel(BrowserAuthReturn.SecondFactor(setOf(SecondFactorMethod.AuthenticatorApp, Recovery)))
            assertEquals(
                SignInStage.SecondFactor(
                    null,
                    setOf(SecondFactorMethod.AuthenticatorApp, Recovery),
                    SecondFactorMethod.AuthenticatorApp,
                ),
                twoOnly.state.value.stage,
                "no passkey the account does not have",
            )

            val all = viewModel(BrowserAuthReturn.SecondFactor(SecondFactorMethod.entries.toSet()))
            assertEquals(
                SecondFactorMethod.AuthenticatorApp,
                (all.state.value.stage as SignInStage.SecondFactor).method,
            )

            val noApp = viewModel(BrowserAuthReturn.SecondFactor(setOf(SecondFactorMethod.Passkey, Recovery)))
            assertEquals(Recovery, (noApp.state.value.stage as SignInStage.SecondFactor).method, "first in order")

            val passkeyOnly = viewModel(BrowserAuthReturn.SecondFactor(setOf(SecondFactorMethod.Passkey)))
            assertEquals(
                SecondFactorMethod.Passkey,
                (passkeyOnly.state.value.stage as SignInStage.SecondFactor).method,
            )
        }

    @Test
    fun aPasskeyTheBackendCannotVerifyIsAPasskeyProblemNotAWrongCode() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    BrowserAuthReturn.SecondFactor(SecondFactorMethod.entries.toSet()),
                    routes =
                        mapOf(
                            MFA_PASSKEY_OPTIONS to (OPTIONS to HttpStatusCode.OK),
                            MFA_VERIFY to (ERROR_INVALID_CODE to HttpStatusCode.Unauthorized),
                        ),
                )
            viewModel.chooseSecondFactor(SecondFactorMethod.Passkey)
            val before = viewModel.state.value.stage

            viewModel.verifySecondFactorWithPasskey { "{}" }
            advanceUntilIdle()

            assertEquals(AuthProblem.PasskeyRejected, viewModel.state.value.problem)
            assertEquals(before, viewModel.state.value.stage, "still on the passkey step")
            assertFalse(viewModel.state.value.busy, "a second try runs")
            assertEquals(SecondFactorMethod.Passkey, (before as SignInStage.SecondFactor).method)
        }

    @Test
    fun theOtherSecondFactorFailuresKeepTheirMeaning() =
        runTest(dispatcher) {
            val cases =
                mapOf(
                    ERROR_INVALID_CODE to HttpStatusCode.Unauthorized to AuthProblem.InvalidCode,
                    ERROR_BACKOFF to HttpStatusCode.TooManyRequests to AuthProblem.TooManyAttempts(false, null),
                    ERROR to HttpStatusCode.Unauthorized to AuthProblem.Expired,
                )
            cases.forEach { (answer, expected) ->
                val viewModel =
                    viewModel(
                        BrowserAuthReturn.SecondFactor(SecondFactorMethod.entries.toSet()),
                        routes = mapOf(MFA_VERIFY to answer),
                    )

                viewModel.verifySecondFactor("123456")
                advanceUntilIdle()

                assertEquals(expected, viewModel.state.value.problem, answer.first)
            }
            val passkeyBackoff =
                viewModel(
                    BrowserAuthReturn.SecondFactor(SecondFactorMethod.entries.toSet()),
                    routes =
                        mapOf(
                            MFA_PASSKEY_OPTIONS to (OPTIONS to HttpStatusCode.OK),
                            MFA_VERIFY to (ERROR_BACKOFF to HttpStatusCode.TooManyRequests),
                        ),
                )
            passkeyBackoff.verifySecondFactorWithPasskey { "{}" }
            advanceUntilIdle()
            assertEquals(AuthProblem.TooManyAttempts(false, null), passkeyBackoff.state.value.problem)
        }

    @Test
    fun theBackendsRedirectErrorsMapToProblems() {
        assertEquals(AuthProblem.Cancelled, AuthProblem.fromWebSignInError("access_denied"))
        assertEquals(AuthProblem.Unavailable, AuthProblem.fromWebSignInError("provider_unavailable"))
        assertEquals(AuthProblem.Unavailable, AuthProblem.fromWebSignInError("account_unavailable"))
        assertEquals(AuthProblem.AccountExists, AuthProblem.fromWebSignInError("account_exists"))
        assertEquals(AuthProblem.AccountExists, AuthProblem.fromCode(409, "account_exists"), "the native answer")
        assertEquals(AuthProblem.Expired, AuthProblem.fromWebSignInError("invalid_state"))
        assertEquals(AuthProblem.Expired, AuthProblem.fromWebSignInError("invalid_token"))
        assertEquals(AuthProblem.Expired, AuthProblem.fromWebSignInError(null))
    }

    private fun TestScope.viewModel(
        browserReturn: BrowserAuthReturn? = null,
        refresh: Pair<String, HttpStatusCode> = ERROR to HttpStatusCode.Unauthorized,
        calls: MutableList<String> = mutableListOf(),
        routes: Map<String, Pair<String, HttpStatusCode>> = emptyMap(),
    ): SignInViewModel {
        val client =
            mockBackendClient(dispatcher) { request ->
                val path = request.url.encodedPath
                calls += path
                val routed = routes[path]
                when {
                    path == "/v1/auth/refresh" -> respondJson(refresh.first, refresh.second)
                    routed != null -> respondJson(routed.first, routed.second)
                    else -> respondJson(ERROR, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        val session = SessionManager(remote, MemoryTokenStore(), clock = FixedClock(Instant.fromEpochSeconds(NOW)))
        return SignInViewModel(AuthRepository(remote, session, DeviceName { null }), browserReturn)
    }

    private fun startAnswer(url: String) = """{"authorization_url":"$url"}"""

    private companion object {
        const val NOW = 1_800_000_000L
        const val SIGN_UP = "/v1/auth/email/sign-up"
        const val START = "/v1/auth/google/start"
        const val NONCE_PATH = "/v1/auth/nonce"
        const val NONCE = """{"nonce":"n","expires_in":300}"""
        const val MFA_VERIFY = "/v1/auth/mfa/verify"
        const val MFA_PASSKEY_OPTIONS = "/v1/auth/mfa/passkey/options"
        const val OPTIONS = """{"request_id":"r","public_key":{"challenge":"AAAA"}}"""
        const val ERROR_INVALID_CODE = """{"error":{"code":"invalid_code","message":"m","request_id":"x"}}"""
        const val ERROR_BACKOFF = """{"error":{"code":"mfa_backoff","message":"m","request_id":"x"}}"""
        const val SENT = """{"status":"sent","expires_in":600}"""
        const val ERROR = """{"error":{"code":"unauthorized","message":"m","request_id":"x"}}"""
        const val TOKENS = """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u"}"""
    }
}
