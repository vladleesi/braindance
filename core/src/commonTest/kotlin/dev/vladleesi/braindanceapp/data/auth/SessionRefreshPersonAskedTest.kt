// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Amendment 3: a person asking again ([PersonAsked]) skips the default pause, never the server's. */
class SessionRefreshPersonAskedTest : SessionRefreshTestBase() {
    /** T-C22: inside the default pause, a person's call tries again with the same key, and a screen's call does not. */
    @Test
    fun aPersonAskingAgainSkipsTheDefaultPause() =
        runTest(dispatcher) {
            val backend = failing(sends = 2)
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }
            clock.now = clock.now + 1.seconds

            assertFailsWith<AuthException> { manager.accessToken() }
            assertEquals(2, backend.refreshes, "a screen's call sends nothing during the pause")
            assertEquals("a2", asked { manager.accessToken() })

            assertEquals(listOf(1, 2, 3), backend.attempts)
            assertEquals(1, backend.keys.toSet().size, "the same key goes on")
        }

    /** T-C23: the part of the pause the server asked for holds for a person too, up to 60 s. */
    @Test
    fun aPersonWaitsForWhatTheServerAsked() =
        runTest(dispatcher) {
            // 429 with 40 s: blocked at 10 s with the time left, sends at 40 s.
            serverPause(HttpStatusCode.TooManyRequests, "40") { manager, backend ->
                clock.now = clock.now + 10.seconds
                val blocked = assertFailsWith<AuthException> { asked { manager.accessToken() } }
                assertEquals(AuthProblem.TooManyAttempts(locked = false, retryAfterSeconds = 30), blocked.problem)
                assertEquals(1, backend.refreshes)
                clock.now = clock.now + 30.seconds
                asked { manager.accessToken() }
                assertEquals(2, backend.refreshes)
            }
            // 503 with 5 s: blocked at 2 s.
            serverPause(HttpStatusCode.ServiceUnavailable, "5") { manager, backend ->
                clock.now = clock.now + 2.seconds
                assertFailsWith<AuthException> { asked { manager.accessToken() } }
                assertEquals(1, backend.refreshes)
            }
            // 2 s: the server's part ends before the default pause, and only a person may go on then.
            serverPause(HttpStatusCode.TooManyRequests, "2") { manager, backend ->
                clock.now = clock.now + 1.seconds
                assertFailsWith<AuthException> { asked { manager.accessToken() } }
                clock.now = clock.now + 1.seconds
                assertFailsWith<AuthException> { manager.accessToken() }
                assertEquals(1, backend.refreshes, "nothing sent before the server's wait ended, or for a screen")
                asked { manager.accessToken() }
                assertEquals(2, backend.refreshes)
            }
            // A wait far too long counts as 60 s.
            serverPause(HttpStatusCode.TooManyRequests, "100000") { manager, backend ->
                clock.now = clock.now + 59_900.milliseconds
                assertFailsWith<AuthException> { asked { manager.accessToken() } }
                clock.now = clock.now + 100.milliseconds
                asked { manager.accessToken() }
                assertEquals(2, backend.refreshes)
            }
        }

    /**
     * T-C24: the marker travels from an account request through the HTTP client's auth plugin, so the refresh the
     * plugin starts knows who asked. Runs through the whole client configuration on every platform.
     */
    @Test
    fun theMarkerReachesTheRefreshThroughTheHttpClient() =
        runTest(dispatcher) {
            val backend = failing(sends = 2)
            val (manager, remote) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }
            clock.now = clock.now + 1.seconds

            assertFailsWith<AuthException> { remote.sessions() }
            assertEquals(2, backend.refreshes, "a screen's account request refreshes nothing during the pause")
            asked { remote.sessions() }

            assertEquals(3, backend.refreshes)
            assertEquals(1, backend.requests.count { it.url.encodedPath == "/v1/me/sessions" }, "sent once refreshed")
        }

    /** T-C25: a person's call that waited behind a running refresh shares its failure, and does not start another. */
    @Test
    fun aPersonWhoWaitedSharesTheRunningRefresh() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer =
                        { number -> if (number <= 3) awaitCancellation() else null }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            val screen = async { runCatching { manager.accessToken() } }
            val person =
                async {
                    delay(1.seconds)
                    runCatching { asked { manager.accessToken() } }
                }

            assertIs<AuthException>(screen.await().exceptionOrNull())
            assertIs<AuthException>(person.await().exceptionOrNull(), "the person got the refresh's own failure")
            assertEquals(3, backend.refreshes)
            assertEquals("a2", asked { manager.accessToken() }, "a person asking afterwards tries again")
            assertEquals(4, backend.refreshes)
        }

    /** T-C26: a person's refresh that fails starts a new pause, and the key and attempts go on. */
    @Test
    fun aFailedPersonsRefreshStartsANewPause() =
        runTest(dispatcher) {
            val backend = failing(sends = 4)
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }
            clock.now = clock.now + 1.seconds
            assertFailsWith<AuthException> { asked { manager.accessToken() } }

            // Past the first pause, inside the one the person's refresh started.
            clock.now = clock.now + 4_500.milliseconds
            assertFailsWith<AuthException> { manager.accessToken() }
            assertEquals(4, backend.refreshes)
            clock.now = clock.now + 500.milliseconds
            assertEquals("a2", manager.accessToken())

            assertEquals(listOf(1, 2, 3, 4, 5), backend.attempts)
            assertEquals(1, backend.keys.toSet().size)
        }

    /** T-C26: on a connection that never answers, a person's refresh still sends exactly three attempts. */
    @Test
    fun aPersonsRefreshOnAHangingConnectionSendsThree() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number <= 2) respondJson("{}", HttpStatusCode.ServiceUnavailable) else awaitCancellation()
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }
            clock.now = clock.now + 1.seconds

            assertFailsWith<AuthException> { asked { manager.accessToken() } }

            assertEquals(5, backend.refreshes)
        }

    private suspend fun <T> asked(block: suspend () -> T): T = withContext(PersonAsked) { block() }

    /** A backend whose first [sends] refreshes answer 503 and change nothing. */
    private fun failing(sends: Int) =
        FakeBackend().apply {
            refreshAnswer =
                { number -> if (number <= sends) respondJson("{}", HttpStatusCode.ServiceUnavailable) else null }
        }

    /** A signed-in manager whose first refresh got [status] with [retryAfter], then [check]. */
    private suspend fun serverPause(
        status: HttpStatusCode,
        retryAfter: String,
        check: suspend (SessionManager, FakeBackend) -> Unit,
    ) {
        val backend =
            FakeBackend().apply {
                refreshAnswer = { number ->
                    respondJson(error("rate_limited"), status, HttpHeaders.RetryAfter to retryAfter).takeIf {
                        number ==
                            1
                    }
                }
            }
        val (manager, _) = setUp(backend, MemoryTokenStore())
        signIn(manager)
        expire()
        assertFailsWith<AuthException> { manager.accessToken() }
        check(manager, backend)
    }
}
