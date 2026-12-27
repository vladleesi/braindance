// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * An answer whose body stream breaks off in the browser: the browser rejects the read with its own error object, which
 * is a Throwable that is not an Exception. Ktor's byte channel wraps it, so the read fails with an I/O exception and
 * [errorCodeOrNull] takes it for an answer without a code.
 */
class BrowserBodyReadFailureTest {
    @Test
    fun aBodyStreamThatBreaksOffReadsAsAnIoFailureWhoseCauseIsTheBrowsersError() =
        runTest {
            val failure =
                withBrokenBodyStream { client ->
                    assertFailsWith<IOException> {
                        client.prepareGet(URL) { expectSuccess = false }.execute { it.bodyAsText() }
                    }
                }

            assertEquals("TypeError", failure.cause.asDynamic().name as String)
        }

    @Test
    fun aBodyStreamThatBreaksOffGivesNoCode() =
        runTest {
            withBrokenBodyStream { client ->
                assertNull(client.prepareGet(URL) { expectSuccess = false }.execute { it.errorCodeOrNull() })
            }
        }
}

private const val URL = "http://backend.test/v1/anything"

/** Runs [block] with `fetch` answering 400 whose body stream fails after it starts, and puts the real one back. */
private suspend fun <T> withBrokenBodyStream(block: suspend (HttpClient) -> T): T {
    val browser: dynamic = js("globalThis")
    val realFetch: dynamic = browser.fetch
    browser.fetch = brokenBodyFetch()
    val client = HttpClient(Js)
    try {
        return block(client)
    } finally {
        client.close()
        browser.fetch = realFetch
    }
}

private fun brokenBodyFetch(): dynamic =
    js(
        """
        (function () {
            var stream = new ReadableStream({
                start: function (controller) {
                    controller.error(new TypeError('network error'));
                }
            });
            return Promise.resolve(new Response(stream, { status: 400, headers: { 'Content-Type': 'application/json' } }));
        })
        """,
    )
