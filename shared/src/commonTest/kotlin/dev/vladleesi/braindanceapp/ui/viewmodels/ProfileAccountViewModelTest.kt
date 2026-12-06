// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.StoredSession
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ProfileAccountViewModelTest : ViewModelTest() {
    @Test
    fun aGuestIsShownWithoutAnyRequest() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = ProfileAccountViewModel(repository(calls, stored = null))
            advanceUntilIdle()

            assertEquals(ProfileAccount.Guest, viewModel.account.value)
            assertEquals(emptyList(), calls)
        }

    @Test
    fun aRememberedNameShowsAtOnceAndIsCheckedInTheBackground() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val calls = mutableListOf<String>()
            val viewModel = ProfileAccountViewModel(repository(calls, stored = session(label = "Ann"), gate = gate))
            runCurrent()

            assertEquals(
                ProfileAccount.SignedIn("Ann", resolving = false),
                viewModel.account.value,
                "no wait for the network",
            )
            assertEquals(listOf("GET /v1/me"), calls)

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(ProfileAccount.SignedIn("Ann2"), viewModel.account.value, "the checked name replaces it")
        }

    @Test
    fun withoutAnyNameThePlaceholderShowsOnlyWhileTheRequestRuns() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val viewModel =
                ProfileAccountViewModel(repository(mutableListOf(), stored = session(label = null), gate = gate))
            runCurrent()

            assertEquals(ProfileAccount.SignedIn(name = null, resolving = true), viewModel.account.value)

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(ProfileAccount.SignedIn("Ann2"), viewModel.account.value)
        }

    @Test
    fun whenTheNameCannotBeReadTheCardStopsWaitingAndStaysNeutral() =
        runTest(dispatcher) {
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        meStatus = HttpStatusCode.ServiceUnavailable,
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(name = null, resolving = false), viewModel.account.value)
        }

    private fun session(label: String?) = StoredSession("u", "r", "a", NOW + 900, label)

    private suspend fun TestScope.repository(
        calls: MutableList<String>,
        stored: StoredSession?,
        gate: CompletableDeferred<Unit>? = null,
        meStatus: HttpStatusCode = HttpStatusCode.OK,
    ): AuthRepository {
        lateinit var session: SessionManager
        val cache = AccountCache()
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                calls += "${request.method.value} ${request.url.encodedPath}"
                gate?.await()
                if (meStatus == HttpStatusCode.OK) {
                    respondJson(ME)
                } else {
                    respondJson(ERROR_UNAVAILABLE, meStatus)
                }
            }
        val store = MemoryTokenStore().also { it.session = stored }
        session =
            SessionManager(
                AuthRemote(client),
                store,
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                onEnded = cache::clear,
            )
        return AuthRepository(AuthRemote(client), session, DeviceName { null }, cache)
    }

    private companion object {
        const val NOW = 1_800_000_000L
        const val ME =
            """{"id":"u","display_name":"Ann2","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""
        const val ERROR_UNAVAILABLE = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""
    }
}
