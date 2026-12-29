// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.ClearFailingStore
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The tap on Sign out on Android or iOS when the Keystore file or the Keychain item cannot be removed. The person is
 * signed out all the same: the page leaves, nothing fails or is left busy, and the revoke is sent.
 */
class AccountSignOutStoreFailureTest : ViewModelTest() {
    private val store = ClearFailingStore()
    private val requests = mutableListOf<String>()

    private suspend fun signedInPage(): Pair<AccountViewModel, SessionManager> {
        lateinit var session: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                requests += "${request.method.value} ${request.url.encodedPath}"
                respondJson("", HttpStatusCode.NoContent)
            }
        val remote = AuthRemote(client)
        session =
            SessionManager(
                remote,
                store,
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                revokeScope = CoroutineScope(SupervisorJob() + dispatcher),
            )
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        return AccountViewModel(AuthRepository(remote, session, DeviceName { null }, analytics = noAnalytics)) to
            session
    }

    @Test
    fun aStoreThatCannotClearTheSessionStillSignsTheAccountPageOutAndSendsTheRevoke() =
        runTest(dispatcher) {
            val (viewModel, session) = signedInPage()
            advanceUntilIdle()
            store.failClears = true

            viewModel.signOut()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertTrue(state.signedOut, "the page leaves")
            assertFalse(state.busy, "nothing is left waiting")
            assertNull(state.problem, "and no failure is shown for a sign-out that worked")
            assertEquals(AuthState.SignedOut, session.state.value)
            assertTrue("POST /v1/auth/logout" in requests, "the revoke was sent: $requests")
        }

    private companion object {
        const val NOW = 1_800_000_000L
    }
}
