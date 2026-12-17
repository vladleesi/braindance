// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The one reader of the backend's error `code`, which the auth and library clients share. */
class ErrorCodeOrNullTest {
    private val dispatcher = StandardTestDispatcher()
    private val body = ByteChannel()
    private var answer: String? = null

    private val client =
        mockBackendClient(dispatcher) {
            val text = answer
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            if (text == null) {
                respond(body, HttpStatusCode.BadRequest, headers)
            } else {
                respond(text, HttpStatusCode.BadRequest, headers)
            }
        }

    @Test
    fun anErrorEnvelopeGivesItsCode() =
        runTest(dispatcher) {
            answer = """{"error":{"code":"unauthorized","message":"m","request_id":"r"}}"""
            val code = client.prepareGet("x") { expectSuccess = false }.execute { it.errorCodeOrNull() }
            assertEquals("unauthorized", code)
        }

    @Test
    fun aBodyThatIsNotAnEnvelopeGivesNull() =
        runTest(dispatcher) {
            answer = "<html>bad gateway</html>"
            assertNull(client.prepareGet("x") { expectSuccess = false }.execute { it.errorCodeOrNull() })
            answer = """{"error":"nope"}"""
            assertNull(client.prepareGet("x") { expectSuccess = false }.execute { it.errorCodeOrNull() })
        }

    @Test
    fun cancellingTheCallerWhileTheBodyIsReadPropagatesAndIsNeverNull() =
        runTest(dispatcher) {
            answer = null
            var returned = false
            val read =
                launch {
                    client.prepareGet("x") { expectSuccess = false }.execute {
                        it.errorCodeOrNull()
                        returned = true
                    }
                }
            advanceUntilIdle()
            read.cancelAndJoin()
            assertTrue(read.isCancelled)
            assertFalse(returned, "the cancelled read returned as if the body had no code")
            body.close()
        }
}
