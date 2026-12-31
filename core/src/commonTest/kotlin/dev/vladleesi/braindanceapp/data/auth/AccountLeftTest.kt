// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every way a player leaves the account on purpose says so, and only once it happened. */
internal class AccountLeftTest : ViewModelTest() {
    private val left = mutableListOf<String>()
    private var failing = false

    private suspend fun TestScope.signedIn(): AuthRepository {
        val client =
            mockBackendClient(dispatcher) { request ->
                when {
                    failing -> respondJson("{}", HttpStatusCode.InternalServerError)
                    request.url.encodedPath == "/v1/me" -> respondJson("""{"erase_after":"2027-01-28T00:00:00Z"}""")
                    else -> respondJson("{}")
                }
            }
        val remote = AuthRemote(client)
        val session = SessionManager(remote, MemoryTokenStore())
        session.restore()
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        advanceUntilIdle()
        return AuthRepository(remote, session, DeviceName { null }, analytics = noAnalytics, onAccountLeft = {
            left +=
                it
        })
    }

    @Test
    fun signingOutSaysSo() =
        runTest(dispatcher) {
            signedIn().signOut()
            assertEquals(listOf("u"), left)
        }

    @Test
    fun signingOutEverywhereSaysSoOnlyWhenItWorked() =
        runTest(dispatcher) {
            val auth = signedIn()
            failing = true
            auth.signOutEverywhere()
            assertEquals(emptyList(), left)

            failing = false
            auth.signOutEverywhere()
            assertEquals(listOf("u"), left)
        }

    @Test
    fun deletingTheAccountSaysSoOnlyWhenItWorked() =
        runTest(dispatcher) {
            val auth = signedIn()
            failing = true
            auth.deleteAccount()
            assertEquals(emptyList(), left)

            failing = false
            auth.deleteAccount()
            assertEquals(listOf("u"), left)
        }
}
