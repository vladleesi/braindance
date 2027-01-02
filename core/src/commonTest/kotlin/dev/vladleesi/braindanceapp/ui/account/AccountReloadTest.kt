// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** T-C27: Try again and a person's account command refresh during the pause after a failed refresh; loads do not. */
class AccountReloadTest : ViewModelTest() {
    private val clock = FixedClock(Instant.fromEpochSeconds(NOW))
    private var refreshFails = true
    private var refreshes = 0
    private var meReads = 0
    private var deletes = 0
    private var holdMe: CompletableDeferred<Unit>? = null

    private suspend fun viewModel(): AccountViewModel {
        lateinit var session: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                when {
                    request.url.encodedPath == "/v1/auth/refresh" -> {
                        refreshes++
                        if (refreshFails) {
                            respondJson("{}", HttpStatusCode.ServiceUnavailable)
                        } else {
                            respondJson(tokens(refreshes))
                        }
                    }
                    request.method == HttpMethod.Delete -> {
                        deletes++
                        respondJson("", HttpStatusCode.NoContent)
                    }
                    request.url.encodedPath == "/v1/me" -> {
                        meReads++
                        holdMe?.await()
                        respondJson(ME)
                    }
                    request.url.encodedPath == "/v1/me/passkeys" -> respondJson(PASSKEYS)
                    else -> respondJson("[]")
                }
            }
        val remote = AuthRemote(client)
        session = SessionManager(remote, MemoryTokenStore(), clock = clock, retryDelay = { 500.milliseconds })
        session.signedIn(TokenResponse("a1", 900, "r1", "s", "u"))
        return AccountViewModel(
            AuthRepository(remote, session, DeviceName { null }, AccountCache(), analytics = noAnalytics),
        )
    }

    @Test
    fun insideThePauseOnlyAPersonsReadOrCommandRefreshes() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            clock.now = clock.now + 15.minutes
            viewModel.load()
            advanceUntilIdle()
            assertIs<AccountLoad.Failed>(viewModel.state.value.load)
            assertEquals(2, refreshes)

            clock.now = clock.now + 1.seconds
            viewModel.load()
            advanceUntilIdle()
            viewModel.load(maxAge = 1.minutes)
            advanceUntilIdle()
            assertEquals(2, refreshes, "a load during the pause sends nothing")

            refreshFails = false
            viewModel.reload()
            advanceUntilIdle()
            assertEquals(3, refreshes, "Try again refreshes during the pause")
            assertIs<AccountLoad.Loaded>(viewModel.state.value.load)

            // Another failed refresh, then the person removes a passkey during the new pause.
            clock.now = clock.now + 15.minutes
            refreshFails = true
            viewModel.load()
            advanceUntilIdle()
            assertEquals(5, refreshes)
            clock.now = clock.now + 1.seconds
            refreshFails = false
            viewModel.removePasskey("p1")
            advanceUntilIdle()

            assertEquals(6, refreshes, "a person's command refreshes during the pause")
            assertEquals(1, deletes)
        }

    @Test
    fun aSecondTryAgainWhileTheReadRunsStartsNothing() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            holdMe = CompletableDeferred()

            viewModel.reload()
            runCurrent()
            viewModel.reload()
            runCurrent()
            assertEquals(1, meReads, "the second tap left the running read alone")
            holdMe?.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, meReads)
            assertIs<AccountLoad.Loaded>(viewModel.state.value.load)
        }

    private fun tokens(number: Int) =
        """{"access_token":"a$number","expires_in":900,"refresh_token":"r$number","session_id":"s","user_id":"u"}"""

    private companion object {
        const val NOW = 1_800_000_000L
        const val ME =
            """{"id":"u","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":1}}"""
        const val PASSKEYS = """[{"id":"p1","name":"Phone","created_at":"2026-12-01T00:00:00Z"}]"""
    }
}
