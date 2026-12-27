// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.koin.dsl.koinApplication
import kotlin.js.Promise
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/**
 * T-C9: in the browser, a refresh attempt that timed out is aborted before the retry is sent, so its late answer can
 * never set a cookie over the retry's. Runs Ktor's real browser engine with the app's own cookie policy against a
 * replaced `fetch`, in real time with a short timeout.
 */
class RefreshAbortTest {
    private val original: dynamic = js("globalThis.fetch")

    @AfterTest
    fun restoreFetch() {
        setFetch(original)
        window.localStorage.clear()
        window.sessionStorage.clear()
    }

    @Test
    fun anAbandonedAttemptIsAbortedBeforeTheRetryIsSent() =
        runTest {
            val calls = mutableListOf<dynamic>()
            var firstAbortedAtRetry: Boolean? = null
            setFetch { _: dynamic, init: dynamic ->
                calls.add(init)
                if (calls.size == 1) {
                    neverSettles()
                } else {
                    firstAbortedAtRetry = calls[0].signal.aborted as Boolean
                    jsonResponse(TOKENS)
                }
            }
            val policy = koinApplication { modules(platformAuthModule()) }.koin.get<CredentialPolicy>()
            val client =
                BackendClient.build(debugHttpLogging = false, baseUrl = "https://backend.test") {
                    credentials = policy
                }
            val store = BrowserTokenStore()
            val manager =
                SessionManager(
                    AuthRemote(client, refreshTimeout = 300.milliseconds),
                    store,
                    retryDelay = { 100.milliseconds },
                )
            manager.signedIn(TokenResponse("a1", expiresIn = 0, sessionId = "s", userId = "u"))

            // Real time: the browser's fetch and the request timeout run on the page's own clock.
            val token = withContext(Dispatchers.Default) { manager.accessToken() }
            client.close()

            assertEquals("a2", token)
            assertEquals(2, calls.size)
            assertEquals(true, firstAbortedAtRetry, "the first fetch was aborted before the second started")
            assertTrue(calls.all { it.keepalive != true }, "no request outlives the page")
            assertEquals("include", calls[1].credentials as String?, "the cookie policy still applies")
            val body = bodyText(calls[1])
            val key = assertNotNull(Regex("\"retry_key\":\"([0-9a-f]{64})\"").find(body), body).groupValues[1]
            val kept = storageText() + document.cookie + window.location.href
            assertFalse(key in kept, "the retry key stays in memory")
        }

    private fun storageText(): String =
        listOf(window.localStorage, window.sessionStorage).joinToString { storage ->
            (0 until storage.length).joinToString { index ->
                val name = storage.key(index).orEmpty()
                name + "=" + storage.getItem(name)
            }
        }

    private companion object {
        const val TOKENS = """{"access_token":"a2","expires_in":900,"session_id":"s","user_id":"u"}"""
    }
}

private fun setFetch(fetch: dynamic) {
    js("globalThis.fetch = fetch")
}

private fun neverSettles(): Promise<dynamic> = js("new Promise(function () {})")

private fun jsonResponse(body: String): Promise<dynamic> =
    js("Promise.resolve(new Response(body, { status: 200, headers: { 'Content-Type': 'application/json' } }))")

/** The request body as text, whether the engine passed a string or bytes. */
private fun bodyText(init: dynamic): String =
    js("typeof init.body === 'string' ? init.body : new TextDecoder().decode(init.body)")
