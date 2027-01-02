// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.failingAnalytics
import dev.vladleesi.braindanceapp.testing.TEST_SIGN_UP_KEY
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

/** What sign-in reports to visit counting: once per completed sign-in, under the method that started it. */
class AuthRepositoryAnalyticsTest : ViewModelTest() {
    private val analytics = RecordingAnalytics()
    private var store = MemoryTokenStore()

    /** The paths the backend was asked for, in order. */
    private val requested = mutableListOf<String>()

    private fun login(method: String) = "login" to mapOf("method" to method)

    private fun signUp(method: String) = "sign_up" to mapOf("method" to method)

    private suspend fun TestScope.repository(
        routes: Map<String, Pair<String, HttpStatusCode>>,
        counting: Analytics = analytics,
    ): AuthRepository =
        repository(counting) { request ->
            val reply = routes[request.url.encodedPath.trimStart('/')]
            if (reply == null) respondJson(ERROR, HttpStatusCode.NotFound) else respondJson(reply.first, reply.second)
        }

    private suspend fun TestScope.repository(
        counting: Analytics = analytics,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): AuthRepository {
        val client =
            mockBackendClient(dispatcher) { request ->
                requested += request.url.encodedPath.trimStart('/')
                handler(request)
            }
        val remote = AuthRemote(client)
        val session = SessionManager(remote, store, clock = FixedClock(Instant.fromEpochSeconds(NOW)))
        session.restore()
        return AuthRepository(remote, session, DeviceName { null }, analytics = counting)
    }

    private val ok = HttpStatusCode.OK

    @Test
    fun anEmailAndPasswordSignInIsALoginByEmail() =
        runTest(dispatcher) {
            val auth = repository(mapOf("v1/auth/password" to (TOKENS to ok)))

            assertIs<AuthResult.Success<SignInStep>>(auth.passwordSignIn("ann@example.test", "a long password"))

            assertEquals(listOf(login("email")), analytics.reported)
        }

    @Test
    fun aSignInStaysSignedInWhenTheCountingServiceFails() =
        runTest(dispatcher) {
            val auth =
                repository(
                    mapOf("v1/auth/email/verify" to (TOKENS_NEW_USER to ok)),
                    counting = failingAnalytics(),
                )

            assertIs<AuthResult.Success<SignInStep>>(auth.emailVerify("ann@example.test", "123456", TEST_SIGN_UP_KEY))

            assertIs<AuthState.SignedIn>(auth.state.value)
        }

    @Test
    fun aCodeFromTheEmailIsASignUpForANewAccountAndALoginForAnOldOne() =
        runTest(dispatcher) {
            val fresh = repository(mapOf("v1/auth/email/verify" to (TOKENS_NEW_USER to ok)))
            fresh.emailVerify("ann@example.test", "123456", TEST_SIGN_UP_KEY)
            assertEquals(listOf(signUp("email")), analytics.reported)

            analytics.clear()
            store = MemoryTokenStore()
            val old = repository(mapOf("v1/auth/email/verify" to (TOKENS to ok)))
            old.emailVerify("ann@example.test", "123456", TEST_SIGN_UP_KEY)
            assertEquals(listOf(login("email")), analytics.reported)
        }

    @Test
    fun aGoogleOrAppleSheetIsASignUpForANewAccountAndALoginForAnOldOne() =
        runTest(dispatcher) {
            val credential = ProviderCredential("id-token")
            for ((provider, name) in mapOf(NativeProvider.Google to "google", NativeProvider.Apple to "apple")) {
                for ((answer, expected) in mapOf(TOKENS_NEW_USER to signUp(name), TOKENS to login(name))) {
                    analytics.clear()
                    store = MemoryTokenStore()
                    val auth =
                        repository(mapOf("v1/auth/nonce" to (NONCE to ok), "v1/auth/$name/token" to (answer to ok)))

                    auth.signInWith(provider) { credential }

                    assertEquals(listOf(expected), analytics.reported, "$name $answer")
                }
            }
        }

    @Test
    fun aPasskeySignInIsALoginByPasskey() =
        runTest(dispatcher) {
            val auth =
                repository(
                    mapOf("v1/auth/passkey/options" to (OPTIONS to ok), "v1/auth/passkey/verify" to (TOKENS to ok)),
                )

            auth.passkeySignIn { """{"id":"c"}""" }

            assertEquals(listOf(login("passkey")), analytics.reported)
        }

    @Test
    fun aSecondFactorFinishesTheSignInUnderTheMethodThatStartedItAndNothingIsReportedBefore() =
        runTest(dispatcher) {
            val auth =
                repository(
                    mapOf(
                        "v1/auth/password" to (MFA_REQUIRED to ok),
                        "v1/auth/mfa/verify" to (TOKENS to ok),
                        "v1/auth/mfa/passkey/options" to (OPTIONS to ok),
                    ),
                )

            val step = auth.passwordSignIn("ann@example.test", "a long password")
            assertIs<AuthResult.Success<SignInStep>>(step)
            assertIs<SignInStep.SecondFactor>(step.value)
            assertEquals(emptyList(), analytics.reported, "the sign-in is not complete yet")

            auth.verifyAuthenticatorCode("t", "123456")

            assertEquals(listOf(login("email")), analytics.reported)
        }

    @Test
    fun eachWayToFinishASecondFactorIsOneLogin() =
        runTest(dispatcher) {
            val routes =
                mapOf(
                    "v1/auth/password" to (MFA_REQUIRED to ok),
                    "v1/auth/mfa/verify" to (TOKENS to ok),
                    "v1/auth/mfa/passkey/options" to (OPTIONS to ok),
                )
            val finish: List<suspend (AuthRepository) -> Unit> =
                listOf(
                    { it.verifyAuthenticatorCode("t", "123456") },
                    { it.verifyRecoveryCode("t", "ABCD-EFGH") },
                    { it.verifyPasskey("t") { """{"id":"c"}""" } },
                )
            for ((index, second) in finish.withIndex()) {
                analytics.clear()
                store = MemoryTokenStore()
                val auth = repository(routes)
                auth.passwordSignIn("ann@example.test", "a long password")
                second(auth)
                assertEquals(listOf(login("email")), analytics.reported, "way $index")
            }
        }

    @Test
    fun aSecondFactorWithNothingRememberedBelongsToABrowserReturnFromGoogle() =
        runTest(dispatcher) {
            val auth = repository(mapOf("v1/auth/mfa/verify" to (TOKENS to ok)))

            auth.verifyAuthenticatorCode(null, "123456")

            assertEquals(listOf(login("google")), analytics.reported)
        }

    @Test
    fun aRememberedMethodNeverReachesTheNextSignIn() =
        runTest(dispatcher) {
            val auth =
                repository(
                    mapOf(
                        "v1/auth/password" to (MFA_REQUIRED to ok),
                        "v1/auth/mfa/verify" to (TOKENS to ok),
                    ),
                )
            auth.passwordSignIn("ann@example.test", "a long password")
            auth.verifyAuthenticatorCode("t", "123456")
            analytics.clear()

            // A new sign-in finished by a second factor with no first factor of this page: a return from Google.
            auth.verifyAuthenticatorCode(null, "123456")

            assertEquals(listOf(login("google")), analytics.reported, "not the email of the sign-in before")
        }

    @Test
    fun aWrongCodeAndARefusedSignInReportNothing() =
        runTest(dispatcher) {
            val auth =
                repository(
                    mapOf(
                        "v1/auth/password" to (ERROR_INVALID to HttpStatusCode.Unauthorized),
                        "v1/auth/mfa/verify" to (ERROR_INVALID to HttpStatusCode.Unauthorized),
                        "v1/auth/email/verify" to (ERROR_INVALID to HttpStatusCode.Unauthorized),
                    ),
                )

            auth.passwordSignIn("ann@example.test", "wrong")
            auth.verifyAuthenticatorCode("t", "000000")
            auth.emailVerify("ann@example.test", "000000", TEST_SIGN_UP_KEY)

            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aCancelledPasskeyReportsNothing() =
        runTest(dispatcher) {
            val auth = repository(mapOf("v1/auth/passkey/options" to (OPTIONS to ok)))

            auth.passkeySignIn { throw AuthException(AuthProblem.Cancelled) }

            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aSignInRefusedBecauseAnotherPageHoldsAnAccountReportsNothing() =
        runTest(dispatcher) {
            val browser = Browser(dispatcher)
            val tab = browser.tab("one", analytics = analytics)
            tab.manager.restore()
            // Another tab signs in after this page loaded as a guest.
            browser.flag = "bob"

            val result = tab.repository.passwordSignIn("ann@example.test", "a long password")

            assertIs<AuthResult.Failure>(result)
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aReturnFromGoogleIsASignUpWhenTheFirstRefreshSaysTheAccountIsNew() =
        runTest(dispatcher) {
            val auth = repository(mapOf("v1/auth/refresh" to (TOKENS_NEW_USER to ok)))

            assertEquals(AuthResult.Success(true), auth.completeBrowserSignIn())

            assertEquals(listOf(signUp("google")), analytics.reported)
        }

    @Test
    fun aReturnFromGoogleIsALoginWhenTheAnswerSaysFalseOrNothingAtAll() =
        runTest(dispatcher) {
            for (answer in listOf(TOKENS_OLD_USER, TOKENS)) {
                analytics.clear()
                store = MemoryTokenStore()
                val auth = repository(mapOf("v1/auth/refresh" to (answer to ok)))

                assertEquals(AuthResult.Success(true), auth.completeBrowserSignIn(), answer)

                assertEquals(listOf(login("google")), analytics.reported, answer)
            }
        }

    @Test
    fun aReturnFromGoogleThatGaveNoSessionReportsNothing() =
        runTest(dispatcher) {
            val auth = repository(mapOf("v1/auth/refresh" to (ERROR to HttpStatusCode.Unauthorized)))

            assertEquals(AuthResult.Success(false), auth.completeBrowserSignIn())

            assertEquals(emptyList(), analytics.reported, "no cookie session")
        }

    @Test
    fun aReturnFromGoogleWhoseFirstAnswerWasLostIsOneSignUpFromTheRetry() =
        runTest(dispatcher) {
            val attempts = mutableListOf<String>()
            val auth =
                repository { request ->
                    attempts += (request.body as TextContent).text
                    if (attempts.size == 1) throw IOException("The answer was lost")
                    respondJson(TOKENS_NEW_USER, ok)
                }

            assertEquals(AuthResult.Success(true), auth.completeBrowserSignIn())

            assertEquals(2, attempts.size, "the same refresh was sent again")
            val keys = attempts.map { Regex("\"retry_key\":\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
            assertEquals(1, keys.toSet().size, "under one key: $attempts")
            assertEquals(listOf(true, true), attempts.map { "\"retry_attempt\"" in it }, "and numbered")
            assertEquals(listOf(signUp("google")), analytics.reported)
        }

    @Test
    fun aReturnFromGoogleWhoseRetryAlsoFailedReportsNothingAndTheNextTryReportsOnce() =
        runTest(dispatcher) {
            var sent = 0
            val auth =
                repository {
                    sent += 1
                    if (sent <= 2) throw IOException("The answer was lost") else respondJson(TOKENS_NEW_USER, ok)
                }

            assertIs<AuthResult.Failure>(auth.completeBrowserSignIn())
            assertEquals(emptyList(), analytics.reported, "no session, no event")

            assertEquals(AuthResult.Success(true), auth.completeBrowserSignIn())
            assertEquals(listOf(signUp("google")), analytics.reported)
        }

    @Test
    fun restoringASessionAndRefreshingItReportNothingWhateverTheAnswerSaysOfTheAccount() =
        runTest(dispatcher) {
            // The access token has run out, so using the session refreshes it, an ordinary refresh.
            store = MemoryTokenStore().apply { session = StoredSession("u", "refresh", "access", NOW - 10) }
            val auth =
                repository(
                    mapOf(
                        "v1/auth/refresh" to (TOKENS_NEW_USER to ok),
                        "v1/me" to (ME to ok),
                        "v1/me/sessions" to ("[]" to ok),
                        "v1/me/passkeys" to ("[]" to ok),
                    ),
                )
            auth.restore()
            advanceUntilIdle()

            assertEquals(AuthResult.Success(true), auth.prepareSession())
            auth.account()

            assertEquals(1, requested.count { it == "v1/auth/refresh" }, "a refresh was sent and answered new_user")
            assertEquals(emptyList(), analytics.reported)
        }

    private companion object {
        const val NOW = 1_800_000_000L
        const val NONCE = """{"nonce":"n","expires_in":300}"""
        const val OPTIONS = """{"request_id":"r","public_key":{"challenge":"AAAA"}}"""
        const val ERROR = """{"error":{"code":"unauthorized","message":"m","request_id":"x"}}"""
        const val ERROR_INVALID = """{"error":{"code":"invalid_code","message":"m","request_id":"x"}}"""
        const val TOKENS = """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u"}"""
        const val TOKENS_OLD_USER =
            """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u","new_user":false}"""
        const val TOKENS_NEW_USER =
            """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u","new_user":true}"""
        const val MFA_REQUIRED = """{"mfa_required":true,"mfa_token":"t","expires_in":300,"methods":["otp"]}"""
        const val ME =
            """{"id":"u","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""
    }
}
