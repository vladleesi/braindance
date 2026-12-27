// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A store like the browser's: a sign-in written with no passkey IDs keeps the ones it remembered for the same account.
 */
private class HintStore(
    private val browser: Browser,
    var hintsOf: String?,
    var hints: List<String>,
) : TokenStore {
    private var memory: StoredSession? = null

    override suspend fun read(): StoredSession? = memory ?: browser.flag?.let { StoredSession(it, null, null, 0) }

    override suspend fun write(session: StoredSession) {
        val kept = if (session.passkeyIds.isEmpty() && hintsOf == session.userId) hints else session.passkeyIds
        hintsOf = session.userId
        hints = kept
        memory = session.copy(refreshToken = null, passkeyIds = kept)
        browser.flag = session.userId
    }

    override suspend fun clear() {
        memory = null
        hintsOf = null
        hints = emptyList()
        browser.flag = null
    }

    override fun sharedAccount(): SharedAccount = browser.flag?.let(SharedAccount::Named) ?: SharedAccount.None

    override suspend fun update(session: StoredSession) {
        memory = session.copy(refreshToken = null)
        hints = session.passkeyIds
    }

    override suspend fun clearIfAccount(userId: String) {
        memory = null
        if (browser.flag == userId) clear()
    }
}

class RememberedPasskeysTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    @Test
    fun theSameAccountSigningInAgainKeepsItsHintsAndLaterChangesStartFromThem() =
        runTest(dispatcher) {
            val store = HintStore(browser, hintsOf = null, hints = emptyList())
            val tab = browser.tab("one", store = store)
            tab.repository.passwordSignIn("ann@example.test", "a long password")
            tab.manager.updateDevicePasskeys("ann") { listOf("p1") }

            tab.manager.signedIn(TokenResponse("again", 900, null, "session-2", "ann"))
            assertEquals(listOf("p1"), tab.manager.devicePasskeyIds("ann"), "the page still knows the hint")
            assertEquals(listOf("p1"), store.hints, "and so does the store")

            tab.manager.updateDevicePasskeys("ann") { it + "p2" }
            assertEquals(listOf("p1", "p2"), store.hints, "the new hint is added to the remembered one")
        }

    @Test
    fun aSignInAfterSigningOutStartsWithoutTheHints() =
        runTest(dispatcher) {
            val store = HintStore(browser, hintsOf = null, hints = emptyList())
            val tab = browser.tab("one", store = store)
            tab.repository.passwordSignIn("ann@example.test", "a long password")
            tab.manager.updateDevicePasskeys("ann") { listOf("p1") }

            tab.manager.signedOut()
            tab.manager.signedIn(TokenResponse("again", 900, null, "session-2", "ann"))

            assertEquals(emptyList(), tab.manager.devicePasskeyIds("ann"))
            assertEquals(emptyList(), store.hints)
        }
}
