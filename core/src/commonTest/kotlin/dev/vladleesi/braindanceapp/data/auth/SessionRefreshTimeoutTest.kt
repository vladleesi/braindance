// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** An engine's own timeouts count as no answer in time, and the details of the pause a `Retry-After` sets. */
class SessionRefreshTimeoutTest : SessionRefreshTestBase() {
    /**
     * OkHttp on Android ends an attempt with its own read timeout, often just before Ktor's request timeout. That is no
     * answer in time like any other, so a third attempt follows the second.
     */
    @Test
    fun anEngineReadTimeoutAllowsTheThirdAttempt() =
        engineTimeoutsAllowTheThirdAttempt { SocketTimeoutException("Read timed out") }

    /** A connection that never opens is no answer in time as well, whatever stage the attempt stalled at. */
    @Test
    fun anEngineConnectTimeoutAllowsTheThirdAttempt() =
        engineTimeoutsAllowTheThirdAttempt { ConnectTimeoutException("Connect timed out") }

    private fun engineTimeoutsAllowTheThirdAttempt(timeout: () -> Throwable) =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number <= 2) {
                            // The engine's timer, just before Ktor's own 10 s.
                            delay(ENGINE_TIMEOUT)
                            throw timeout()
                        }
                        null
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a2", manager.accessToken())

            assertEquals(listOf(0L, 10_400L, 20_800L), backend.refreshSentAt)
            assertEquals(listOf(1, 2, 3), backend.attempts)
            assertEquals("r2", store.session?.refreshToken)
        }

    /** The server's `Retry-After` as the client reads it: whole seconds only, in ASCII digits. */
    @Test
    fun retryAfterIsReadAsWholeSecondsOnly() {
        val cases: List<Pair<String?, Duration?>> =
            listOf(
                null to null,
                "" to null,
                "5" to 5.seconds,
                " 5 " to 5.seconds,
                "0" to Duration.ZERO,
                "-5" to null,
                "+5" to null,
                "5.0" to null,
                // Arabic-Indic five: a digit, but not one the header allows.
                "٥" to null,
                // Too long to read as a number: the longest pause, which the session manager caps at 60 s.
                "12345678901234567890" to 86_400.seconds,
                "Wed, 21 Oct 2026 07:28:00 GMT" to null,
            )
        for ((value, expected) in cases) assertEquals(expected, retryAfter(value), "Retry-After: $value")
    }

    /** A `Retry-After` shorter than the default pause does not shorten it. */
    @Test
    fun aShortRetryAfterKeepsTheDefaultPause() =
        runTest(dispatcher) {
            val (manager, backend) = failOnceWith(HttpStatusCode.TooManyRequests, retryAfter = "1", throwFirst = false)

            clock.now = clock.now + 4_900.milliseconds
            assertFailsWith<AuthException> { manager.accessToken() }
            assertEquals(1, backend.refreshes)
            clock.now = clock.now + 100.milliseconds
            assertNotNull(manager.accessToken())
            assertEquals(2, backend.refreshes)
        }

    /**
     * Every caller of a rate limit is told the seconds left, rounded up, and never more than the 60 s the pause lasts,
     * the first caller included.
     */
    @Test
    fun theSecondsLeftAreRoundedUpAndCapped() =
        runTest(dispatcher) {
            val failure = assertFailsWith<AuthException> { failOnceWith(HttpStatusCode.TooManyRequests, "100000") }
            assertEquals(AuthProblem.TooManyAttempts(locked = false, retryAfterSeconds = 60), failure.problem)

            val (manager, _) = failOnceWith(HttpStatusCode.TooManyRequests, retryAfter = "40", throwFirst = false)
            clock.now = clock.now + 39_500.milliseconds
            val during = assertFailsWith<AuthException> { manager.accessToken() }
            assertEquals(AuthProblem.TooManyAttempts(locked = false, retryAfterSeconds = 1), during.problem)
        }

    /**
     * A signed-in manager whose first refresh got [status] with [retryAfter]; later refreshes follow the backend's
     * rule. With [throwFirst], the first failure is rethrown to the caller.
     */
    private suspend fun failOnceWith(
        status: HttpStatusCode,
        retryAfter: String,
        throwFirst: Boolean = true,
    ): Pair<SessionManager, FakeBackend> {
        val backend =
            FakeBackend().apply {
                refreshAnswer = { number ->
                    respondJson(error("rate_limited"), status, HttpHeaders.RetryAfter to retryAfter)
                        .takeIf { number == 1 }
                }
            }
        val (manager, _) = setUp(backend, MemoryTokenStore())
        signIn(manager)
        expire()
        val first = runCatching { manager.accessToken() }.exceptionOrNull()
        assertNull(first.takeIf { it !is AuthException }, "the first refresh failed as expected")
        if (throwFirst && first != null) throw first
        return manager to backend
    }

    private companion object {
        val ENGINE_TIMEOUT = 9_900.milliseconds
    }
}
