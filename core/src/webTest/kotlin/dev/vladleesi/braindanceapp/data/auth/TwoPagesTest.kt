// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.TEST_SIGN_UP_KEY
import io.ktor.client.request.get
import kotlinx.browser.window
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two pages of one browser, each with a store and a lock of its own over the real `localStorage` and the real Web
 * Locks. They stand for two tabs: the flag and the lock are what they share. The fake backend plays the cookie jar.
 */
class TwoPagesTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    @AfterTest
    fun cleanUp() {
        window.localStorage.clear()
    }

    private fun page(name: String) = browser.tab(name, store = BrowserTokenStore(), lock = BrowserRefreshLock())

    private fun flag() = window.localStorage.getItem("braindance.signedIn")

    @Test
    fun aFlagThatNamesAnotherAccountStopsEveryCompletionBeforeItIsSent() =
        runTest(dispatcher) {
            val one = page("one")
            window.localStorage.setItem("braindance.signedIn", "bob")
            val attempts =
                listOf(
                    "v1/auth/password" to one.repository.passwordSignIn("ann@example.test", "a long password"),
                    "v1/auth/email/verify" to
                        one.repository.emailVerify(
                            "ann@example.test",
                            "123456",
                            TEST_SIGN_UP_KEY,
                        ),
                    "v1/auth/mfa/verify" to one.repository.verifyAuthenticatorCode(null, "123456"),
                )

            for ((route, result) in attempts) {
                assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), result, route)
                assertTrue(browser.requests(route).isEmpty(), "nothing was sent to $route")
            }
            assertEquals("bob", flag())
            assertEquals(attempts.size, one.events.count { it.startsWith("replaced") })
        }

    @Test
    fun twoPagesThatSignInAtTheSameMomentSendOneCompletionAndEndWithOneAccount() =
        runTest(dispatcher) {
            val one = page("one")
            val two = page("two")

            val first = async { one.repository.passwordSignIn("ann@example.test", "a long password") }
            val second = async { two.repository.passwordSignIn("bob@example.test", "a long password") }
            val results = listOf(first.await(), second.await())

            assertEquals(1, browser.requests("v1/auth/password").size, "exactly one completion was sent")
            assertEquals(1, results.count { it is AuthResult.Success })
            assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), results.single { it is AuthResult.Failure })
            assertEquals(browser.cookieUser, flag(), "the flag names the account the cookie holds")
        }

    @Test
    fun aRefreshIsNotSentWhenTheOtherPageAlreadyChangedTheFlag() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("ann@example.test", "a long password")
            one.events.clear()
            browser.clock.now = browser.clock.now + kotlin.time.Duration.parse("15m")
            window.localStorage.setItem("braindance.signedIn", "bob")
            browser.cookieUser = "bob"

            val status =
                try {
                    one.client
                        .get("v1/me/library")
                        .status.value
                } catch (error: io.ktor.client.plugins.ResponseException) {
                    error.response.status.value
                }

            assertEquals(401, status)
            assertTrue(browser.requests("v1/auth/refresh").isEmpty(), "bob's cookie was not sent as ann's")
            assertEquals("bob", flag())
            assertEquals(1, one.events.count { it.startsWith("replaced") })
        }
}
