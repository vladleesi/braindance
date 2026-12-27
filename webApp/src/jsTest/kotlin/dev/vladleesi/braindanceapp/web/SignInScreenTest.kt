// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath.Companion.RETURN_PATH_KEY
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The sign-in commands keep their step's rules: once while busy, in order, within limits, and after a failure. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SignInScreenTest : FacadeTest() {
    /** The body of each request by its path. Signing in also reads the account, which these tests ignore. */
    private val bodies = mutableMapOf<String, MutableList<String>>()

    private fun HttpRequestData.text(): String =
        (body as? TextContent)?.text.orEmpty().also { bodies.getOrPut(url.encodedPath) { mutableListOf() } += it }

    @Test
    fun theSameCommandTwiceWhileBusySendsOneRequest() =
        runFacadeTest {
            val screen =
                app {
                    delay(1_000)
                    json(TOKENS)
                }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.setEmail("ann@example.com")
            screen.continueWithEmail()

            screen.signIn("correct horse battery staple")
            screen.signIn("correct horse battery staple")
            runCurrent()
            assertTrue(screen.state.get().busy)
            screen.signIn("correct horse battery staple")
            advanceUntilIdle()

            assertEquals(1, requestsTo("/v1/auth/password"))
            assertEquals(SignInStageKind.Done, screen.state.get().stage)
        }

    @Test
    fun commandsOutOfOrderDoNothing() =
        runFacadeTest {
            val screen = app { json(TOKENS) }.openSignIn(null).alsoDisposeLater { dispose() }

            screen.signIn("secret")
            screen.signUp("secret")
            screen.confirmEmail("123456")
            screen.resetPassword("123456", "secret")
            screen.verifySecondFactor("123456")
            screen.startPasswordReset()
            screen.showCreateAccount()
            screen.showForgotPassword()
            advanceUntilIdle()

            assertEquals(emptyList(), requests)
            assertEquals(SignInStageKind.Options, screen.state.get().stage)
        }

    @Test
    fun anImplausibleAddressStaysOnTheFirstStepWithAFieldProblem() =
        runFacadeTest {
            val screen = app { json(TOKENS) }.openSignIn(null).alsoDisposeLater { dispose() }

            listOf("", "ann", "ann@", "@example.com", "ann@example").forEach { address ->
                screen.setEmail(address)
                screen.continueWithEmail()
                runCurrent()

                assertEquals(SignInStageKind.Options, screen.state.get().stage, address)
                assertTrue(screen.state.get().emailProblem, address)
            }
            assertEquals(emptyList(), requests)
        }

    @Test
    fun aHugeAddressAndPasswordAreCutToTheirLimits() =
        runFacadeTest {
            val screen =
                app { request ->
                    request.text().let { json(TOKENS) }
                }.openSignIn(null).alsoDisposeLater { dispose() }

            screen.setEmail("a".repeat(10_000) + "@example.com")
            runCurrent()
            assertEquals(
                254,
                screen.state
                    .get()
                    .email.length,
            )
            screen.setEmail("ann@example.com")
            screen.continueWithEmail()
            screen.signIn("p".repeat(100_000))
            advanceUntilIdle()

            assertTrue("\"password\":\"${"p".repeat(256)}\"" in bodies.getValue("/v1/auth/password").single(), "cut")
        }

    @Test
    fun aFailedSignInShowsWhyAndTheNextTryGoesOut() =
        runFacadeTest {
            var answers = 0
            val screen =
                app {
                    answers++
                    if (answers == 1) {
                        json("""{"error":{"code":"invalid_credentials"}}""", HttpStatusCode.Unauthorized)
                    } else {
                        json(TOKENS)
                    }
                }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.setEmail("ann@example.com")
            screen.continueWithEmail()

            screen.signIn("wrong")
            advanceUntilIdle()
            assertEquals(
                AuthProblemCode.InvalidCredentials,
                screen.state
                    .get()
                    .problem
                    ?.code,
            )
            assertFalse(screen.state.get().busy)
            assertEquals(SignInStageKind.EmailSignIn, screen.state.get().stage)

            screen.signIn("right")
            advanceUntilIdle()

            assertEquals(2, requestsTo("/v1/auth/password"))
            assertEquals(SignInStageKind.Done, screen.state.get().stage)
        }

    @Test
    fun codesAreDigitsOnlyAndWholeBeforeAnythingIsSent() =
        runFacadeTest {
            val screen =
                app { request ->
                    request.text()
                    when (request.url.encodedPath) {
                        "/v1/auth/email/sign-up" -> json("""{"status":"sent","expires_in":600}""")
                        else -> json(TOKENS)
                    }
                }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.setEmail("ann@example.com")
            screen.continueWithEmail()
            screen.showCreateAccount()
            screen.setUsername("ann_plays")
            screen.signUp("a long enough password")
            advanceUntilIdle()
            assertEquals(SignInStageKind.ConfirmEmail, screen.state.get().stage)
            assertEquals("ann@example.com", screen.state.get().codeSentTo)

            listOf("", "12345", "12345a", "abcdef").forEach(screen::confirmEmail)
            advanceUntilIdle()
            assertEquals(0, requestsTo("/v1/auth/email/verify"))

            screen.confirmEmail("123 456")
            advanceUntilIdle()

            assertEquals(1, requestsTo("/v1/auth/email/verify"))
            assertTrue("\"code\":\"123456\"" in bodies.getValue("/v1/auth/email/verify").single())
        }

    @Test
    fun aNewCodeWaitsForTheCountdownOnTheTestClock() =
        runFacadeTest {
            val screen =
                app { json("""{"status":"sent","expires_in":600}""") }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.setEmail("ann@example.com")
            screen.continueWithEmail()
            screen.showCreateAccount()
            screen.setUsername("ann_plays")
            screen.signUp("a long enough password")
            runCurrent()
            assertEquals(60, screen.state.get().resendSeconds)
            assertEquals("1:00", screen.state.get().resendClock)

            screen.resendCode()
            advanceTimeBy(30_000)
            screen.resendCode()
            runCurrent()
            assertEquals(1, requestsTo("/v1/auth/email/sign-up"), "only the sign-up itself")
            assertEquals("0:30", screen.state.get().resendClock)

            advanceTimeBy(30_001)
            assertEquals(0, screen.state.get().resendSeconds)
            screen.resendCode()
            runCurrent()

            assertEquals(2, requestsTo("/v1/auth/email/sign-up"))
        }

    @Test
    fun noStateHoldsThePasswordOrTheCode() =
        runFacadeTest {
            val screen =
                app {
                    json(
                        """{"status":"sent","expires_in":600}""",
                    )
                }.openSignIn(null).alsoDisposeLater { dispose() }
            screen.setEmail("ann@example.com")
            screen.continueWithEmail()
            screen.showCreateAccount()
            screen.setUsername("ann_plays")
            screen.signUp("unforgettable-passphrase")
            advanceUntilIdle()

            val view = JSON.stringify(screen.state.get())
            assertFalse("unforgettable-passphrase" in view, view)
        }

    @Test
    fun googleKeepsThePageToReturnToAndLeavesOnlyForTheProvider() =
        runFacadeTest {
            val credentials = FakeCredentials()
            val screen =
                app(credentials = credentials) {
                    json("""{"authorization_url":"https://accounts.google.com/o/oauth2/v2/auth?x=1"}""")
                }.openSignIn("/games/42").alsoDisposeLater { dispose() }

            screen.signInWithGoogle()
            screen.signInWithGoogle()
            advanceUntilIdle()

            assertEquals(listOf("https://accounts.google.com/o/oauth2/v2/auth?x=1"), credentials.redirects)
            assertEquals("/games/42", window.sessionStorage.getItem(RETURN_PATH_KEY))
            assertTrue(screen.state.get().busy, "the page is leaving")
        }

    @Test
    fun anAddressThatIsNotTheProvidersIsNeverFollowed() =
        runFacadeTest {
            val credentials = FakeCredentials()
            val screen =
                app(credentials = credentials) { json("""{"authorization_url":"https://evil.example/"}""") }
                    .openSignIn("/games/42")
                    .alsoDisposeLater { dispose() }

            screen.signInWithGoogle()
            advanceUntilIdle()

            assertEquals(emptyList(), credentials.redirects)
            assertNull(window.sessionStorage.getItem(RETURN_PATH_KEY))
            assertEquals(
                AuthProblemCode.Unexpected,
                screen.state
                    .get()
                    .problem
                    ?.code,
            )
        }

    @Test
    fun backFromTheProviderEnablesTheButtonsAndForgetsTheReturn() =
        runFacadeTest {
            val restore = PageRestore()
            val screen =
                app(restored = restore) { json("""{"authorization_url":"https://accounts.google.com/x"}""") }
                    .openSignIn("/popular")
                    .alsoDisposeLater { dispose() }
            screen.signInWithGoogle()
            advanceUntilIdle()

            restore.restore()
            runCurrent()

            assertFalse(screen.state.get().busy)
            assertNull(window.sessionStorage.getItem(RETURN_PATH_KEY))
        }

    @Test
    fun theNextPageIsAnAppPageAndNeverSignInItself() =
        runFacadeTest {
            val app = app { json(TOKENS) }

            assertEquals(
                "/games/42",
                app
                    .openSignIn("/games/42")
                    .alsoDisposeLater { dispose() }
                    .state
                    .get()
                    .nextPath,
            )
            assertEquals(
                "/games/42",
                app
                    .openSignIn("/game/42")
                    .alsoDisposeLater { dispose() }
                    .state
                    .get()
                    .nextPath,
            )
            listOf(null, "", "/sign-in", "/nope", "https://evil.example/", "//evil.example").forEach { returnTo ->
                val nextPath =
                    app
                        .openSignIn(returnTo)
                        .alsoDisposeLater { dispose() }
                        .state
                        .get()
                        .nextPath
                assertEquals("/", nextPath, "$returnTo")
            }
        }

    @Test
    fun aSecondFactorReturnOffersOnlyWhatThisBrowserCanUse() =
        runFacadeTest {
            val methods = setOf(SecondFactorMethod.Passkey)
            val app =
                app(
                    credentials = FakeCredentials(supportsPasskeys = false),
                    browserReturn = BrowserAuthReturn.SecondFactor(methods),
                ) { json(TOKENS) }
            assertEquals("/sign-in", app.startPath)

            val view =
                app
                    .openSignIn(null)
                    .alsoDisposeLater { dispose() }
                    .state
                    .get()

            assertEquals(SignInStageKind.SecondFactor, view.stage)
            assertEquals(SecondFactorKind.AuthenticatorApp, view.secondFactorMethod)
            assertEquals(listOf(SecondFactorKind.RecoveryCode), view.otherSecondFactorMethods.toList())
            assertEquals(
                SignInStageKind.Options,
                app
                    .openSignIn(null)
                    .alsoDisposeLater { dispose() }
                    .state
                    .get()
                    .stage,
            )
        }

    @Test
    fun aSecondFactorCodeFollowsTheMethodOnScreen() =
        runFacadeTest {
            val screen =
                app(browserReturn = BrowserAuthReturn.SecondFactor(SecondFactorMethod.entries.toSet())) { request ->
                    request.text()
                    json(TOKENS)
                }.openSignIn(null).alsoDisposeLater { dispose() }

            screen.verifySecondFactor("12345")
            screen.chooseSecondFactor(SecondFactorKind.RecoveryCode)
            runCurrent()
            assertEquals(SecondFactorKind.RecoveryCode, screen.state.get().secondFactorMethod)
            screen.verifySecondFactor("  ")
            advanceUntilIdle()
            assertEquals(0, requests.size)

            screen.verifySecondFactor("abcd-efgh")
            advanceUntilIdle()

            assertEquals(1, requestsTo("/v1/auth/mfa/verify"))
            val sent = bodies.getValue("/v1/auth/mfa/verify").single()
            assertTrue("\"recovery_code\":\"abcd-efgh\"" in sent, sent)
        }

    private companion object {
        const val TOKENS = """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u"}"""
    }
}
