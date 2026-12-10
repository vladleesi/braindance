// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SessionRefreshTest : SessionRefreshTestBase() {
    @Test
    fun parallelRejectionsShareOneRefresh() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager, accessToken = "stale")

            (1..5).map { async { remote.sessions() } }.awaitAll()

            assertEquals(1, backend.refreshes, "one refresh for five rejected requests")
            assertEquals("r2", store.session?.refreshToken)
            assertEquals("a2", manager.accessToken())
        }

    @Test
    fun anExpiringTokenIsRefreshedBeforeSending() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)
            expire()

            remote.sessions()

            assertEquals(1, backend.refreshes)
            assertEquals(1, backend.requests.count { it.url.encodedPath == "/v1/me/sessions" }, "no rejected attempt")
        }

    @Test
    fun aRefusedRefreshSignsOut() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer =
                        { respondJson(error("unauthorized"), HttpStatusCode.Unauthorized) }
                }
            val (manager, remote) = setUp(backend)
            signIn(manager, accessToken = "stale")

            val failure = assertFailsWith<AuthException> { remote.sessions() }

            assertEquals(AuthProblem.SessionEnded, failure.problem)
            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(store.session, "tokens erased from the device")
        }

    /**
     * T-C2. Replaces aNetworkFailureKeepsTheSessionAndIsNotRetried: since backend 0.25.0 a refresh whose answer was
     * lost is sent once more with its retry key. The exact count also catches a refresh sent without `once()`, which
     * the HTTP client would retry on its own. Each gateway status is checked, since each is retried for its own reason.
     */
    @Test
    fun aGatewayErrorIsRetriedExactlyOnceAndKeepsTheSession() =
        runTest(dispatcher) {
            for (status in listOf(
                HttpStatusCode.BadGateway,
                HttpStatusCode.ServiceUnavailable,
                HttpStatusCode.GatewayTimeout,
            )) {
                val tokens = MemoryTokenStore()
                val backend = FakeBackend().apply { refreshAnswer = { respondJson("{}", status) } }
                val (manager, remote) = setUp(backend, tokens)
                signIn(manager)
                expire()

                val failure = assertFailsWith<AuthException> { remote.sessions() }

                assertEquals(AuthProblem.Unavailable, failure.problem, "$status")
                assertEquals(2, backend.refreshes, "$status: one automatic retry, never more")
                assertEquals(listOf(1, 2), backend.attempts, "$status")
                assertIs<AuthState.SignedIn>(manager.state.value)
                assertEquals("r1", tokens.session?.refreshToken)
            }
        }

    /** A 200 whose body cannot be read is a lost answer: the retry is re-issued and its token kept. */
    @Test
    fun anUnreadableAnswerIsRetriedAndTheReissuedTokenKept() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { unreadable = { it == 1 } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a3", manager.accessToken())

            assertEquals(listOf(1, 2), backend.attempts)
            assertEquals("r3", store.session?.refreshToken)
            assertEquals(setOf("r3"), backend.liveTokens)
        }

    @Test
    fun aStepUpDemandIsNotARefresh() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)

            val failure = assertFailsWith<AuthException> { remote.totpSetup() }

            assertEquals(AuthProblem.StepUpRequired(withAuthenticator = true), failure.problem)
            assertEquals(0, backend.refreshes)
        }

    @Test
    fun onlyAccountRoutesCarryTheToken() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)

            remote.sessions()
            val client = mockBackendClient(dispatcher, auth = { tokens = { manager } }) { with(backend) { handle(it) } }
            client.get("v1/games/trending")

            val game = backend.requests.single { it.url.encodedPath == "/v1/games/trending" }
            assertNull(game.headers[HttpHeaders.Authorization], "game reads stay cacheable at the edge")
            val account = backend.requests.single { it.url.encodedPath == "/v1/me/sessions" }
            assertEquals("Bearer a1", account.headers[HttpHeaders.Authorization])
        }

    @Test
    fun appsSendTheRefreshTokenInTheBody() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, _) = setUp(backend)
            signIn(manager, accessToken = "stale")
            expire()

            manager.accessToken()

            val refresh = backend.requests.single { it.url.encodedPath == "/v1/auth/refresh" }
            val key = assertNotNull(backend.keys.single())
            assertEquals(
                """{"refresh_token":"r1","retry_key":"$key","retry_attempt":1}""",
                (refresh.body as TextContent).text,
            )
            assertEquals("braindance", refresh.headers["X-Requested-With"])
        }

    @Test
    fun aStoredSessionIsRestoredAtStart() =
        runTest(dispatcher) {
            store.session = StoredSession("u", "r1", "a1", clock.now.epochSeconds + 600)
            val (manager, _) = setUp(FakeBackend())

            manager.restore()

            assertEquals(AuthState.SignedIn("u"), manager.state.value)
            assertEquals("a1", manager.accessToken())
        }

    @Test
    fun aFetchFailureThatIsNotAnExceptionIsANetworkProblem() =
        runTest(dispatcher) {
            // The browser engine reports a failed fetch as a JsError: a Throwable, not an Exception.
            val client = mockBackendClient(dispatcher) { throw NotAnException() }
            val repository =
                AuthRepository(
                    AuthRemote(client),
                    SessionManager(AuthRemote(client), store, clock = clock),
                    DeviceName { null },
                )

            assertEquals(AuthResult.Failure(AuthProblem.Network), repository.passwordSignIn("a@example.com", "p"))
        }

    /** T-C1: the backend rotated the token, and the connection dropped before its answer arrived. */
    @Test
    fun aLostAnswerIsRecoveredByOneRetryWithTheSameKey() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { afterCommit = { if (it == 1) throw IOException("connection reset") } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a3", manager.accessToken())

            assertEquals(2, backend.refreshes)
            assertEquals(1, backend.keys.toSet().size, "the same key for both attempts")
            assertEquals(listOf(1, 2), backend.attempts)
            assertIs<AuthState.SignedIn>(manager.state.value)
            assertEquals("r3", store.session?.refreshToken, "the re-issued token is kept")
            assertEquals(setOf("r3"), backend.liveTokens, "the lost successor was replaced, not kept beside it")
            assertEquals(0, backend.reuseDetected)
        }

    /** T-C3 */
    @Test
    fun refusalsAndRateLimitsAreSentOnce() =
        runTest(dispatcher) {
            for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.BadRequest)) {
                val tokens = MemoryTokenStore()
                val backend = FakeBackend().apply { refreshAnswer = { respondJson(error("x"), status) } }
                val (manager, _) = setUp(backend, tokens)
                signIn(manager)
                expire()

                assertNull(manager.accessToken(), "$status")

                assertEquals(1, backend.refreshes, "$status is final")
                assertEquals(AuthState.SignedOut, manager.state.value)
                assertNull(tokens.session)
            }
            val tokens = MemoryTokenStore()
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { respondJson(error("rate_limited"), HttpStatusCode.TooManyRequests) }
                }
            val (manager, _) = setUp(backend, tokens)
            signIn(manager)
            expire()

            val failure = assertFailsWith<AuthException> { manager.accessToken() }

            assertIs<AuthProblem.TooManyAttempts>(failure.problem)
            assertEquals(1, backend.refreshes, "429 is final")
            assertIs<AuthState.SignedIn>(manager.state.value)
            assertEquals("r1", tokens.session?.refreshToken)
        }

    /** T-C4, first half: a slow backend that answers within the attempt's ten seconds needs one request. */
    @Test
    fun anAnswerAfterSevenSecondsNeedsOneAttempt() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { afterCommit = { delay(7.seconds) } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a2", manager.accessToken())

            assertEquals(1, backend.refreshes)
            assertEquals("r2", store.session?.refreshToken)
        }

    /** T-C4, second half: the attempt gives up at ten seconds, and the retry follows half a second later. */
    @Test
    fun anAttemptGivesUpAtTenSecondsAndTheRetryFollowsHalfASecondLater() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { afterCommit = { if (it == 1) delay(11.seconds) } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a3", manager.accessToken())

            assertEquals(listOf(0L, 10_500L), backend.refreshSentAt)
            assertEquals("r3", store.session?.refreshToken)
            assertEquals(setOf("r3"), backend.liveTokens)
        }

    /** T-C5 */
    @Test
    fun aCancelledCallerDoesNotStopAStartedRefresh() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { afterCommit = { delay(2.seconds) } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            val caller = launch { manager.accessToken() }
            advanceTimeBy(1.seconds)
            caller.cancel()
            advanceUntilIdle()

            assertEquals("r2", store.session?.refreshToken, "the answer was stored after the caller left")
            assertEquals("a2", manager.accessToken())
            assertEquals(1, backend.refreshes, "no second refresh follows")
            assertEquals(setOf("r2"), backend.liveTokens)
        }

    /** T-C6 */
    @Test
    fun theRetryKeyIsRandomHexAndLastsUntilARotationIsStored() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number <= 4) respondJson("{}", HttpStatusCode.ServiceUnavailable) else null
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            repeat(2) {
                assertFailsWith<AuthException> { manager.accessToken() }
                // Past the pause a failed refresh leaves, so the next caller sends again.
                clock.now = clock.now + SessionManager.COOL_DOWN
            }
            assertEquals("a2", manager.accessToken())
            expire()
            assertEquals("a3", manager.accessToken())

            val keys = backend.keys.map(::assertNotNull)
            assertTrue(keys.all { HEX_64.matches(it) }, "$keys")
            assertEquals(1, keys.take(5).toSet().size, "one key across the failed operations and the one that worked")
            assertEquals(listOf(1, 2, 3, 4, 5, 1), backend.attempts)
            assertNotEquals(keys[4], keys[5], "a new key once a rotation is stored")
        }

    /** T-C6: a sign-in or a sign-out ends the key with the session it was for. */
    @Test
    fun aSignInOrASignOutStartsANewKey() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number in setOf(1, 2, 4, 5)) respondJson("{}", HttpStatusCode.ServiceUnavailable) else null
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertFailsWith<AuthException> { manager.accessToken() }
            signIn(manager)
            expire()
            manager.accessToken()
            expire()
            assertFailsWith<AuthException> { manager.accessToken() }
            manager.signedOut()
            signIn(manager)
            expire()
            manager.runCatching { accessToken() }

            val keys = backend.keys
            assertEquals(listOf(1, 2, 1, 1, 2, 1), backend.attempts)
            assertNotEquals(keys[1], keys[2], "the sign-in started a new key")
            assertNotEquals(keys[4], keys[5], "the session after a sign-out has a new key")
        }

    /** T-C7 */
    @Test
    fun aSupersededAttemptKeepsTheSessionAndIsRetried() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number == 1) respondJson(error("refresh_superseded"), HttpStatusCode.Conflict) else null
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a2", manager.accessToken())

            assertEquals(listOf(1, 2), backend.attempts)
            assertEquals("r2", store.session?.refreshToken)
        }

    /** T-C7, with the amendment's case: a 409, then a refusal on the next attempt, ends the session. */
    @Test
    fun aSupersededAttemptThenARefusalSignsOut() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { number ->
                        if (number == 1) {
                            respondJson(error("refresh_superseded"), HttpStatusCode.Conflict)
                        } else {
                            respondJson(error("unauthorized"), HttpStatusCode.Unauthorized)
                        }
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertNull(manager.accessToken())

            assertEquals(2, backend.refreshes)
            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(store.session)
        }

    /** T-C7: a 409 stores nothing and does not sign out, even on the last attempt, which after a 409 is the third. */
    @Test
    fun aSupersededLastAttemptStoresNothingAndKeepsTheSession() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer = { respondJson(error("refresh_superseded"), HttpStatusCode.Conflict) }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertFailsWith<AuthException> { manager.accessToken() }

            assertEquals(listOf(1, 2, 3), backend.attempts)
            assertIs<AuthState.SignedIn>(manager.state.value)
            assertEquals("r1", store.session?.refreshToken)
        }

    /**
     * T-C8. The first attempt's answer comes after the client's timeout. Its request must be cancelled before the
     * retry is sent, so in a browser its fetch is aborted and a late cookie cannot replace the retry's.
     */
    @Test
    fun anAbandonedAttemptIsCancelledBeforeTheRetryAndItsAnswerIsNeverStored() =
        runTest(dispatcher) {
            var firstCancelledAt: Long? = null
            val backend =
                FakeBackend().apply {
                    afterCommit = { number ->
                        if (number == 1) {
                            try {
                                delay(11.seconds)
                            } catch (cancelled: CancellationException) {
                                firstCancelledAt = now()
                                throw cancelled
                            }
                        }
                    }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a3", manager.accessToken())
            val cancelledAt = assertNotNull(firstCancelledAt, "the first attempt's request was cancelled")
            assertTrue(cancelledAt < backend.refreshSentAt[1], "cancelled at $cancelledAt, before the retry")
            advanceTimeBy(30.seconds)
            advanceUntilIdle()

            assertEquals("r3", store.session?.refreshToken, "the retry's token, still")
            assertEquals(2, backend.refreshes)
        }

    /** Client 0.39 against backend 0.24.0: the fields are ignored and the retry is refused as reuse, as before. */
    @Test
    fun anOlderBackendRefusesTheRetryAsReuse() =
        runTest(dispatcher) {
            val backend =
                FakeBackend(retries = false).apply {
                    afterCommit = { if (it == 1) throw IOException("connection reset") }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertNull(manager.accessToken())

            assertEquals(2, backend.refreshes)
            assertEquals(1, backend.reuseDetected)
            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(store.session)
        }

    /** Client 0.39 against backend 0.24.0: a refresh whose answer arrives works exactly as before. */
    @Test
    fun anOlderBackendStillRotates() =
        runTest(dispatcher) {
            val backend = FakeBackend(retries = false)
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            assertEquals("a2", manager.accessToken())
            expire()
            assertEquals("a3", manager.accessToken())

            assertEquals(2, backend.refreshes)
            assertEquals(0, backend.reuseDetected)
        }

    /**
     * A 0.38 request is unchanged: the refresh body only adds the two retry fields, which backend 0.24.0 ignores, and a
     * sign-out sends what it always did.
     */
    @Test
    fun theRefreshAddsOnlyTheRetryFieldsAndSignOutSendsNone() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)
            expire()

            manager.accessToken()
            remote.logout("r2")

            assertEquals(setOf("refresh_token", "retry_key", "retry_attempt"), backend.refreshBodies.single().keys)
            val logout = backend.requests.single { it.url.encodedPath == "/v1/auth/logout" }
            assertEquals("""{"refresh_token":"r2"}""", (logout.body as TextContent).text)
        }

    /** The key and the tokens never reach an address, an error, or the stored session. */
    @Test
    fun theRetryKeyAndTokensStayOutOfAddressesErrorsAndStorage() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { refreshAnswer = { respondJson("{}", HttpStatusCode.BadGateway) } }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()

            val failure = assertFailsWith<AuthException> { manager.accessToken() }

            val key = assertNotNull(backend.keys.first())
            val refreshes = backend.requests.filter { it.url.encodedPath == "/v1/auth/refresh" }
            assertTrue(refreshes.all { it.url.encodedQuery.isEmpty() }, "nothing in the address")
            val errors = generateSequence<Throwable>(failure) { it.cause }.map { "$it ${it.message}" }.toList()
            assertTrue(errors.none { key in it || "r1" in it }, "$errors")
            assertTrue(key !in store.session.toString(), "the key is never stored")
        }

    private class NotAnException : Throwable("fetch failed")

    private companion object {
        val HEX_64 = Regex("^[0-9a-f]{64}$")
    }
}

class MemoryTokenStore : TokenStore {
    var session: StoredSession? = null

    override suspend fun read() = session

    override suspend fun write(session: StoredSession) {
        this.session = session
    }

    override suspend fun clear() {
        session = null
    }
}

class FixedClock(
    var now: Instant,
) : Clock {
    override fun now(): Instant = now
}

class UserAgentTest {
    @Test
    fun browsersAreNamedWithoutVersions() {
        val mac =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/158.0.0.0 Safari/537.36"
        val iphone =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                "Version/18.0 Mobile/15E148 Safari/604.1"
        val edge =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0"
        assertEquals("Chrome on macOS", describeUserAgent(mac))
        assertEquals("Safari on iOS", describeUserAgent(iphone))
        assertEquals("Edge on Windows", describeUserAgent(edge))
        assertNull(describeUserAgent("curl/8.0"))
    }
}
