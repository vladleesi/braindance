// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A page that drops its session from memory (see [SessionManager.dropFromMemory]) must not get it back from anything
 * that began before: a refresh, a sign-in, a read of the stored session, or a write of the label or the passkey IDs.
 * Also the end listeners that a sign-in by cookie and an account change by refresh must run.
 */
class SessionDropTest : SessionRefreshTestBase() {
    @Test
    fun droppingFromMemoryEndsTheSessionOnThePageAndLeavesStorageAndTheBackendAlone() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, _) = setUp(backend)
            signIn(manager)
            val stored = store.session
            val requestsBefore = backend.requests.size

            manager.dropFromMemory()

            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(manager.accessToken(), "no token is handed out, and nothing is read from storage again")
            assertEquals(stored, store.session, "the session stored for the device is not touched")
            assertEquals(requestsBefore, backend.requests.size, "the backend is not told")
        }

    /** The caches that belong to an account, such as the library and the account page, are emptied by this call. */
    @Test
    fun droppingFromMemoryRunsTheSessionEndListenersOnce() =
        runTest(dispatcher) {
            var ended = 0
            val (manager, _) = setUp(FakeBackend(), onEnded = { ended += 1 })
            signIn(manager)
            val endedBySignIn = ended

            manager.dropFromMemory()

            assertEquals(1, ended - endedBySignIn, "the listeners ran once for the drop")
            assertEquals(AuthState.SignedOut, manager.state.value)
        }

    /** What the cookie answers when it belongs to [userId], as on the web, where the body has no refresh token. */
    private fun cookieAnswer(userId: String) =
        """{"access_token":"cookie-token","expires_in":900,"session_id":"s","user_id":"$userId"}"""

    /** What a session is checked against when it ends or changes hands: nothing of the last one may still be there. */
    private inner class Watching(
        backend: FakeBackend,
    ) {
        val seen = mutableListOf<String>()
        val manager: SessionManager

        init {
            lateinit var made: SessionManager
            manager =
                setUp(
                    backend,
                    onEnded = { seen += "ended while ${made.state.value}" },
                    onReplaced = { seen += "replaced while ${made.state.value}" },
                ).first.also { made = it }
        }
    }

    /** A return from a provider or a second factor is a sign-in, whichever account the cookie turns out to hold. */
    @Test
    fun adoptingTheCookieSessionOfAnotherAccountEndsTheLastOneBeforeItIsPublished() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { refreshAnswer = { respondJson(cookieAnswer("bob")) } }
            val watching = Watching(backend)
            signIn(watching.manager)
            watching.seen.clear()

            assertNotNull(watching.manager.adoptCookieSession())

            assertEquals(
                listOf("ended while ${AuthState.SignedIn("u")}"),
                watching.seen,
                "the end listeners ran once, while the old account was still the published one",
            )
            assertEquals(AuthState.SignedIn("bob"), watching.manager.state.value)
        }

    @Test
    fun adoptingTheCookieSessionOfTheSameAccountEndsTheLastOneToo() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { refreshAnswer = { respondJson(cookieAnswer("u")) } }
            val watching = Watching(backend)
            signIn(watching.manager)
            watching.seen.clear()

            assertNotNull(watching.manager.adoptCookieSession())

            assertEquals(1, watching.seen.size, "a new sign-in starts clean, whoever it is: ${watching.seen}")
        }

    /**
     * D23, changed on purpose: a refresh the cookie answers for another account hands its token to nobody. The page
     * holds no session afterwards, the listeners ran once while the old account was still the published one, and the
     * page was told its account was replaced before the new state was published.
     */
    @Test
    fun aRefreshThatTheCookieAnswersForAnotherAccountHandsItsTokenToNobodyAndEndsThePagesSession() =
        runTest(dispatcher) {
            val backend = FakeBackend().apply { refreshAnswer = { respondJson(cookieAnswer("bob")) } }
            val watching = Watching(backend)
            signIn(watching.manager)
            watching.seen.clear()
            expire()

            assertNull(watching.manager.accessToken(), "no token of the answer reaches the caller")

            assertEquals(
                listOf("ended while ${AuthState.SignedIn("u")}", "replaced while ${AuthState.SignedIn("u")}"),
                watching.seen,
            )
            assertEquals(AuthState.SignedOut, watching.manager.state.value)
            assertNull(watching.manager.accessToken(), "and none afterwards either")
        }

    @Test
    fun anOrdinaryRefreshOfTheSameAccountKeepsWhatWasCachedForIt() =
        runTest(dispatcher) {
            val watching = Watching(FakeBackend())
            signIn(watching.manager)
            watching.seen.clear()
            expire()

            assertEquals("a2", watching.manager.accessToken())

            assertTrue(watching.seen.isEmpty(), "a session that only rotated its token is the same session")
        }

    /** A refresh sent before the drop gets its answer afterwards, from a backend that already rotated the token. */
    @Test
    fun aRefreshSentBeforeADropNeverStoresOrPublishesItsAnswer() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            val stored = store.session
            val published = mutableListOf<AuthState>()
            val watching = launch { manager.state.collect { published += it } }
            val answerHeld = CompletableDeferred<Unit>()
            val answerCanGo = CompletableDeferred<Unit>()
            backend.afterCommit = {
                answerHeld.complete(Unit)
                answerCanGo.await()
            }
            val token = async { manager.accessToken() }
            answerHeld.await()
            assertEquals(1, backend.refreshes, "the backend rotated the token and holds the answer")

            manager.dropFromMemory()
            answerCanGo.complete(Unit)
            advanceUntilIdle()

            assertNull(token.await(), "the refresh ends with no token")
            assertEquals(AuthState.SignedOut, manager.state.value)
            assertEquals(stored, store.session, "the answer was not written over the stored session")
            assertEquals(AuthState.SignedOut, published.last(), "nothing signed the page in again: $published")
            assertNull(manager.accessToken(), "and no later call gets a token")
            assertEquals(1, backend.refreshes, "nor sends another refresh")
            watching.cancel()
        }

    @Test
    fun aRefreshWaitingToBeSentAgainIsNotSentOnceTheSessionIsDropped() =
        runTest(dispatcher) {
            // The first attempt fails fast, so the refresh waits to send it again.
            val backend =
                FakeBackend().apply {
                    refreshAnswer =
                        { number -> if (number == 1) respondJson("{}", HttpStatusCode.BadGateway) else null }
                }
            val (manager, _) = setUp(backend)
            signIn(manager)
            expire()
            val token = async { runCatching { manager.accessToken() } }
            runCurrent()
            assertEquals(1, backend.refreshes, "the first attempt was sent, and the second waits")

            manager.dropFromMemory()
            advanceUntilIdle()

            assertEquals(1, backend.refreshes, "the second attempt was never sent")
            assertNull(token.await().getOrNull())
            assertEquals(AuthState.SignedOut, manager.state.value)
        }

    /** A store whose next read or write, when asked to, waits inside until [release] is completed. */
    private class HeldStore(
        private val inner: MemoryTokenStore,
    ) : TokenStore {
        var holdRead = false
        var holdWrite = false
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        private suspend fun hold() {
            entered.complete(Unit)
            release.await()
        }

        override suspend fun read(): StoredSession? {
            val stored = inner.read()
            if (holdRead) hold()
            return stored
        }

        override suspend fun write(session: StoredSession) {
            if (holdWrite) hold()
            inner.write(session)
        }

        override suspend fun clear() = inner.clear()
    }

    private fun TestScope.published(manager: SessionManager): MutableList<AuthState> {
        val states = mutableListOf<AuthState>()
        backgroundScope.launch { manager.state.collect { states += it } }
        return states
    }

    @Test
    fun aLabelBeingStoredWhenThePageDropsItsSessionDoesNotBringTheSessionBack() =
        runTest(dispatcher) {
            val held = HeldStore(MemoryTokenStore())
            val (manager, _) = setUp(FakeBackend(), held)
            signIn(manager)
            val states = published(manager)
            held.holdWrite = true
            val writing = launch { manager.rememberLabel("u", "Ann") }
            held.entered.await()

            manager.dropFromMemory()
            held.release.complete(Unit)
            writing.join()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, manager.state.value)
            assertEquals(AuthState.SignedOut, states.last(), "nothing signed the page in again: $states")
            assertNull(manager.accessToken())
        }

    @Test
    fun passkeyIdsBeingStoredWhenThePageDropsItsSessionDoNotBringTheSessionBack() =
        runTest(dispatcher) {
            val held = HeldStore(MemoryTokenStore())
            val (manager, _) = setUp(FakeBackend(), held)
            signIn(manager)
            held.holdWrite = true
            val writing = launch { manager.updateDevicePasskeys("u") { it + "p1" } }
            held.entered.await()

            manager.dropFromMemory()
            held.release.complete(Unit)
            writing.join()

            assertEquals(AuthState.SignedOut, manager.state.value)
            assertTrue(manager.devicePasskeyIds("u").isEmpty(), "the dropped session's IDs are not served")
            assertNull(manager.accessToken())
        }

    @Test
    fun aSignInBeingStoredWhenThePageDropsItsSessionIsNotPublished() =
        runTest(dispatcher) {
            val held = HeldStore(MemoryTokenStore())
            val (manager, _) = setUp(FakeBackend(), held)
            held.holdWrite = true
            val signingIn = launch { signIn(manager) }
            held.entered.await()

            manager.dropFromMemory()
            held.release.complete(Unit)
            signingIn.join()

            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(manager.accessToken())
        }

    @Test
    fun aStoredSessionBeingReadWhenThePageDropsItsSessionIsNotTakenBack() =
        runTest(dispatcher) {
            val inner = MemoryTokenStore()
            inner.session = StoredSession("u", null, null, 0)
            val held = HeldStore(inner)
            held.holdRead = true
            val (manager, _) = setUp(FakeBackend(), held)
            val restoring = launch { manager.restore() }
            held.entered.await()

            manager.dropFromMemory()
            held.release.complete(Unit)
            restoring.join()

            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(manager.accessToken())
        }

    @Test
    fun aRotationBeingStoredWhenThePageDropsItsSessionIsNotPublished() =
        runTest(dispatcher) {
            val held = HeldStore(MemoryTokenStore())
            val (manager, _) = setUp(FakeBackend(), held)
            signIn(manager)
            expire()
            held.holdWrite = true
            val refreshing = async { manager.accessToken() }
            held.entered.await()

            manager.dropFromMemory()
            held.release.complete(Unit)

            assertNull(refreshing.await())
            assertEquals(AuthState.SignedOut, manager.state.value)
        }

    @Test
    fun aRefreshWaitingForTheMutexWhenThePageDropsItsSessionSendsNothing() =
        runTest(dispatcher) {
            val held = HeldStore(MemoryTokenStore())
            val backend = FakeBackend()
            val (manager, _) = setUp(backend, held)
            signIn(manager)
            held.holdWrite = true
            // A label write holds the mutex, so the refresh below has to wait for it.
            val writing = launch { manager.rememberLabel("u", "Ann") }
            held.entered.await()
            expire()
            val refreshing = async { runCatching { manager.accessToken() } }
            runCurrent()

            manager.dropFromMemory()
            held.release.complete(Unit)
            writing.join()

            assertNull(refreshing.await().getOrNull())
            assertEquals(0, backend.refreshes, "the refresh was never sent")
        }

    @Test
    fun aRefreshWaitingForTheCrossTabLockWhenThePageDropsItsSessionSendsNothing() =
        runTest(dispatcher) {
            val lockHeld = CompletableDeferred<Unit>()
            val lockWaiting = CompletableDeferred<Unit>()
            val lock =
                object : RefreshLock {
                    override suspend fun <T> withLock(block: suspend () -> T): T {
                        lockWaiting.complete(Unit)
                        lockHeld.await()
                        return block()
                    }
                }
            val backend = FakeBackend()
            val (manager, _) = setUp(backend, refreshLock = lock)
            signIn(manager)
            expire()
            val refreshing = async { runCatching { manager.accessToken() } }
            lockWaiting.await()

            manager.dropFromMemory()
            lockHeld.complete(Unit)

            assertNull(refreshing.await().getOrNull())
            assertEquals(0, backend.refreshes, "the refresh was never sent")
            assertEquals(AuthState.SignedOut, manager.state.value)
        }

    @Test
    fun aCookieSignInWaitingForTheMutexWhenThePageDropsItsSessionSendsNothing() =
        runTest(dispatcher) {
            val held = HeldStore(MemoryTokenStore())
            val backend = FakeBackend().apply { refreshAnswer = { respondJson(cookieAnswer("bob")) } }
            val (manager, _) = setUp(backend, held)
            signIn(manager)
            held.holdWrite = true
            // A label write holds the mutex, so the sign-in below has to wait for it.
            val writing = launch { manager.rememberLabel("u", "Ann") }
            held.entered.await()
            val adopting = async { manager.adoptCookieSession() }
            runCurrent()

            manager.dropFromMemory()
            held.release.complete(Unit)
            writing.join()

            assertNull(adopting.await(), "the sign-in began before the drop, so it ends with nothing")
            assertEquals(0, backend.refreshes, "no refresh was sent after the drop")
            assertEquals(AuthState.SignedOut, manager.state.value)
        }
}
