// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * What the real Keychain does when it cannot be used, which is the failure behind the abort of an unsigned build after
 * a tap on Profile (C5-iOS-crash): the Simulator's bare test binary has no Keychain (`errSecNotAvailable`), as an app
 * without its entitlement has none (`errSecMissingEntitlement`) and a device that is not unlocked yet refuses a read
 * (`errSecInteractionNotAllowed`). The store throws, and the session's callers must meet an [AuthException], which
 * every one of them handles. With a Keychain this test has nothing to force, and says so.
 */
class KeychainFailureTest {
    private val store = KeychainTokenStore(service = "dev.vladleesi.braindanceapp.test.failure")

    @Test
    fun aKeychainThatCannotBeUsedFailsTheStoreAndTheSessionManagerReportsItAsUnavailable() =
        runTest {
            if (store.isAvailable()) {
                println("SKIPPED: KeychainFailureTest needs a process without a Keychain, and this one has one")
                return@runTest
            }
            assertFailsWith<IllegalStateException> { store.read() }
            val manager =
                SessionManager(
                    AuthRemote(mockBackendClient(StandardTestDispatcher(testScheduler)) { respondJson("{}") }),
                    store,
                )

            val failure = assertFailsWith<AuthException> { manager.restore() }

            assertEquals(AuthProblem.Unavailable, failure.problem)
            assertIs<IllegalStateException>(failure.cause)
            assertEquals(AuthState.Unknown, manager.state.value, "nobody can say whether a session exists")
        }
}
