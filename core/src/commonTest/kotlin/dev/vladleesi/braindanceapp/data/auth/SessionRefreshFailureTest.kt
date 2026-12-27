// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Amendment 2: the random retry delay, the attempts allowed per refresh, and the pause a failed refresh leaves. */
class SessionRefreshFailureTest : SessionRefreshTestBase() {
    /** T-C11: half a second plus up to one more, at random, in whole milliseconds. */
    @Test
    fun theRetryDelayIsHalfASecondPlusUpToOneMoreAtRandom() {
        val random = Random(SEED)
        val draws = List(10_000) { jitteredRetryDelay(random) }

        assertTrue(draws.all { it >= 500.milliseconds && it <= 1_500.milliseconds }, "${draws.min()} to ${draws.max()}")
        assertTrue(
            draws.any { it < 700.milliseconds } && draws.any { it > 1_300.milliseconds },
            "spread over the range",
        )
        assertTrue(draws.all { it.inWholeMicroseconds % 1_000 == 0L }, "whole milliseconds")
    }

    /** T-C12: each retry waits its own draw, after the previous attempt ended. */
    @Test
    fun eachRetryWaitsItsOwnDelayAfterThePreviousAttemptEnded() =
        runTest(dispatcher) {
            val delays = ArrayDeque(listOf(700.milliseconds, 1_300.milliseconds))
            val backend = FakeBackend().apply { refreshAnswer = { awaitCancellation() } }
            val (manager, _) = setUp(backend, retryDelay = { delays.removeFirst() })
            signIn(manager)
            expire()

            assertFailsWith<AuthException> { manager.accessToken() }

            assertEquals(listOf(0L, 10_700L, 22_000L), backend.refreshSentAt)
        }

    /** T-C13: a fast failure is retried once, a timeout or a 409 up to twice, and never more than three sends. */
    @Test
    fun anOperationSendsAThirdAttemptOnlyAfterATimeoutOrA409() =
        runTest(dispatcher) {
            val cases =
                listOf(
                    listOf("503", "503") to 2,
                    listOf("timeout", "503") to 2,
                    listOf("503", "timeout", "ok") to 3,
                    listOf("409", "409", "ok") to 3,
                    // A fourth answer exists only to show that no fourth attempt is sent.
                    listOf("timeout", "timeout", "timeout", "503") to 3,
                )
            for ((script, sends) in cases) {
                val tokens = MemoryTokenStore()
                val backend =
                    FakeBackend().apply {
                        refreshAnswer = { number ->
                            scripted(script.getOrNull(number - 1))
                        }
                    }
                val (manager, _) = setUp(backend, tokens)
                signIn(manager)
                expire()

                val result = runCatching { manager.accessToken() }

                assertEquals((1..sends).toList(), backend.attempts, "$script")
                assertIs<AuthState.SignedIn>(manager.state.value, "$script")
                val stored = if (script.getOrNull(sends - 1) == "ok") "r2" else "r1"
                assertEquals(stored, tokens.session?.refreshToken, "$script")
                assertEquals(stored == "r2", result.isSuccess, "$script: $result")
            }
        }

    /** T-C14: a backend that starts in 25 s and then runs every request it got, in order, is caught by the third. */
    @Test
    fun aSlowStartIsAnsweredByTheThirdAttempt() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { holding = true }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            launch {
                delay(25.seconds)
                backend.processHeld()
            }

            val callers = (1..2).map { async { manager.accessToken() } }.awaitAll()

            assertEquals(listOf("a4", "a4"), callers)
            assertEquals(listOf(1, 2, 3), backend.attempts)
            assertEquals("r4", store.session?.refreshToken)
            assertEquals(setOf("r4"), backend.liveTokens)
            assertEquals(0, backend.reuseDetected)
        }

    /** T-C15: callers that wait on a failing refresh share its failure and send nothing of their own. */
    @Test
    fun callersTogetherShareOneFailedRefresh() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = {
                        respondJson(
                            "{}",
                            HttpStatusCode.ServiceUnavailable,
                        )
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            val results = (1..2).map { async { runCatching { manager.accessToken() } } }.awaitAll()

            assertEquals(2, backend.refreshes)
            results.forEach {
                assertEquals(
                    AuthProblem.Unavailable,
                    assertIs<AuthException>(it.exceptionOrNull()).problem,
                )
            }
            assertIs<AuthState.SignedIn>(manager.state.value)
        }

    /** T-C16: nothing is sent for 5 s after a failure, and then the same key goes on. */
    @Test
    fun aFailureIsSharedForFiveSecondsAndTheSameKeyGoesOn() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer =
                        { number -> if (number <= 2) respondJson("{}", HttpStatusCode.ServiceUnavailable) else null }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }

            clock.now = clock.now + 4_900.milliseconds
            assertFailsWith<AuthException> { manager.accessToken() }
            assertEquals(2, backend.refreshes, "nothing sent during the pause")
            clock.now = clock.now + 100.milliseconds
            assertEquals("a2", manager.accessToken())

            assertEquals(listOf(1, 2, 3), backend.attempts)
            assertEquals(1, backend.keys.toSet().size, "the same key after the pause")
        }

    /** T-C16, variant: both answers lost after the backend rotated, then the caller after the pause is re-issued. */
    @Test
    fun twiceLostAnswersAreRecoveredAfterThePause() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { afterCommit = { if (it <= 2) throw IOException("connection reset") } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }

            clock.now = clock.now + SessionManager.COOL_DOWN
            assertEquals("a4", manager.accessToken())

            assertEquals(listOf(1, 2, 3), backend.attempts)
            assertEquals(setOf("r4"), backend.liveTokens)
            assertEquals(0, backend.reuseDetected)
        }

    /** T-C17: an answer with Retry-After is not retried, and the pause lasts as long as it asks, up to 60 s. */
    @Test
    fun retryAfterEndsTheOperationAndSetsThePause() =
        runTest(dispatcher) {
            suspend fun case(
                status: HttpStatusCode,
                retryAfter: String,
                code: String,
                sends: Int,
                pause: Duration,
                check: (AuthProblem) -> Unit = {},
            ) {
                val tokens = MemoryTokenStore()
                val backend =
                    FakeBackend().apply {
                        refreshAnswer = { number ->
                            val answer = respondJson(error(code), status, HttpHeaders.RetryAfter to retryAfter)
                            answer.takeIf { number <= sends }
                        }
                    }
                val (manager, _) = setUp(backend, tokens)
                signIn(manager)
                expire()
                assertFailsWith<AuthException> { manager.accessToken() }
                assertEquals(sends, backend.refreshes, "$status $retryAfter")

                clock.now = clock.now + pause - 1.seconds
                val during = assertFailsWith<AuthException> { manager.accessToken() }
                check(during.problem)
                assertEquals(sends, backend.refreshes, "$status $retryAfter: nothing sent during the pause")
                clock.now = clock.now + 1.seconds
                assertNotNull(manager.accessToken(), "$status $retryAfter: sent once the pause ended")
                assertEquals(sends + 1, backend.refreshes)
            }

            case(HttpStatusCode.ServiceUnavailable, "5", "unavailable", sends = 1, pause = 5.seconds)
            case(HttpStatusCode.TooManyRequests, "40", "rate_limited", sends = 1, pause = 40.seconds) { problem ->
                assertEquals(AuthProblem.TooManyAttempts(locked = false, retryAfterSeconds = 1), problem)
            }
            case(HttpStatusCode.TooManyRequests, "100000", "rate_limited", sends = 1, pause = 60.seconds)
            // A date or anything else is no Retry-After: the 503 is retried, the 429 is not, and the pause is 5 s.
            case(
                HttpStatusCode.ServiceUnavailable,
                "Wed, 21 Oct 2026 07:28:00 GMT",
                "unavailable",
                sends = 2,
                pause = 5.seconds,
            )
            case(HttpStatusCode.TooManyRequests, "soon", "rate_limited", sends = 1, pause = 5.seconds)
        }

    /**
     * T-C18: a sign-in and a return from a provider are never held back by an earlier failure. The clock never moves
     * after a failure here, so the pause is still on whenever the next refresh is asked for.
     */
    @Test
    fun aSignInIsNeverHeldBackByAnEarlierFailure() =
        runTest(dispatcher) {
            val failing = setOf(1, 2, 4, 5, 7, 8)
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number in failing) respondJson("{}", HttpStatusCode.ServiceUnavailable) else null
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertFailsWith<AuthException> { manager.accessToken() }
            signIn(manager)
            assertEquals("a2", manager.refreshAfterRejection("a1"), "a new sign-in refreshes at once")

            assertFailsWith<AuthException> { manager.refreshAfterRejection("a2") }
            manager.adoptCookieSession()
            assertEquals(6, backend.refreshes, "a return from a provider refreshes at once")

            signIn(manager)
            assertFailsWith<AuthException> { manager.refreshAfterRejection("a1") }
            manager.signedOut()
            signIn(manager)
            manager.runCatching { refreshAfterRejection("a1") }
            assertEquals(9, backend.refreshes, "a sign-in after a sign-out refreshes at once")
        }

    /** T-C19: a clock set back before the failure ends the pause. */
    @Test
    fun aClockSetBackEndsThePause() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer =
                        { number -> if (number <= 2) respondJson("{}", HttpStatusCode.ServiceUnavailable) else null }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }

            clock.now = clock.now - 1.seconds

            assertEquals("a2", manager.accessToken())
            assertEquals(3, backend.refreshes)
        }

    /** T-C20: a 500 or a 52x is sent once, and its failure is shared with the next caller. */
    @Test
    fun aServerErrorIsSentOnceAndShared() =
        runTest(dispatcher) {
            for (status in listOf(HttpStatusCode.InternalServerError, HttpStatusCode(522, "Connection Timed Out"))) {
                val tokens = MemoryTokenStore()
                val backend = FakeBackend().apply { refreshAnswer = { respondJson("{}", status) } }
                val (manager, _) = setUp(backend, tokens)
                signIn(manager)
                expire()

                assertFailsWith<AuthException> { manager.accessToken() }
                clock.now = clock.now + 1.seconds
                assertFailsWith<AuthException> { manager.accessToken() }

                assertEquals(1, backend.refreshes, "$status")
                assertIs<AuthState.SignedIn>(manager.state.value)
                assertEquals("r1", tokens.session?.refreshToken)
            }
        }

    private companion object {
        const val SEED = 20261209
    }
}
