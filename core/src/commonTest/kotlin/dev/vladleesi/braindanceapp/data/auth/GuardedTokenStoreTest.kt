// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.time.Instant

/**
 * A store that fails (a Keychain that is locked or lacks its entitlement, a full disk) reaches the session's callers as
 * the [AuthException] they already handle and never as the store's own exception (C5-iOS-crash). Cancellation passes
 * through, the session is not taken for ended, and the store is read again once it works.
 */
class GuardedTokenStoreTest {
    private fun TestScope.manager(store: TokenStore): SessionManager =
        SessionManager(
            AuthRemote(mockBackendClient(StandardTestDispatcher(testScheduler)) { respondJson("{}") }),
            store,
            clock = FixedClock(NOW),
        )

    private fun session() = StoredSession("u", "r", "a", NOW.epochSeconds + 900, null)

    @Test
    fun aReadThatFailsIsUnavailableAndTheSessionStaysUnknownUntilTheStoreWorks() =
        runTest {
            val store = FailingTokenStore().also { it.session = session() }
            val manager = manager(store)

            val failure = assertFailsWith<AuthException> { manager.restore() }

            assertEquals(AuthProblem.Unavailable, failure.problem)
            assertIs<IllegalStateException>(failure.cause)
            assertEquals(AuthState.Unknown, manager.state.value, "not signed out: nobody knows")

            store.failure = null
            manager.restore()
            assertEquals(AuthState.SignedIn("u"), manager.state.value)
            assertEquals(2, store.reads)
        }

    @Test
    fun theAccessTokenOfASessionThatCannotBeReadIsUnavailableToo() =
        runTest {
            val manager = manager(FailingTokenStore())

            val failure = assertFailsWith<AuthException> { manager.accessToken() }

            assertEquals(AuthProblem.Unavailable, failure.problem)
        }

    @Test
    fun aWriteAndAClearThatFailAreUnavailable() =
        runTest {
            val store = FailingTokenStore(failure = null)
            val manager = manager(store)
            manager.restore()
            store.failure = IllegalStateException("Keychain write failed: -25308")

            val write = assertFailsWith<AuthException> { manager.signedIn(TokenResponse("a", 900, "r", "s", "u")) }
            assertEquals(AuthProblem.Unavailable, write.problem)
            val clear = assertFailsWith<AuthException> { manager.signedOut() }
            assertEquals(AuthProblem.Unavailable, clear.problem)
        }

    @Test
    fun cancellationAndAuthFailuresPassThroughUntouched() =
        runTest {
            val cancelled = CancellationException("stop")
            val auth = AuthException(AuthProblem.Network)

            assertSame(
                cancelled,
                assertFailsWith<CancellationException> { GuardedTokenStore(throwing(cancelled)).read() },
            )
            assertSame(auth, assertFailsWith<AuthException> { GuardedTokenStore(throwing(auth)).read() })
        }

    private fun throwing(error: Exception): TokenStore =
        object : TokenStore {
            override suspend fun read(): StoredSession? = throw error

            override suspend fun write(session: StoredSession) = throw error

            override suspend fun clear() = throw error
        }

    private companion object {
        val NOW = Instant.fromEpochSeconds(1_800_000_000L)
    }
}
