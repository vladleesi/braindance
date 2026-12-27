// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A WebAuthn call the browser rejects ends as an [AuthException] with the matching problem, never as an exception that
 * escapes the sign-in flow and leaves its buttons disabled. `navigator.credentials` is replaced with a stub.
 */
class BrowserCredentialsTest {
    @AfterTest
    fun restore() = restoreCredentials()

    @Test
    fun closedDialogIsCancelled() =
        runTest {
            rejectWith("NotAllowedError")

            assertEquals(AuthProblem.Cancelled, problemOf { BrowserCredentials().getPasskey(REQUEST_OPTIONS) })
            assertEquals(AuthProblem.Cancelled, problemOf { BrowserCredentials().createPasskey(CREATION_OPTIONS) })
        }

    @Test
    fun passkeyAlreadyOnTheDeviceIsReported() =
        runTest {
            rejectWith("InvalidStateError")

            assertEquals(AuthProblem.PasskeyExists, problemOf { BrowserCredentials().createPasskey(CREATION_OPTIONS) })
        }

    @Test
    fun otherErrorsAreRejectedPasskeys() =
        runTest {
            rejectWith("SecurityError")
            assertEquals(AuthProblem.PasskeyRejected, problemOf { BrowserCredentials().getPasskey(REQUEST_OPTIONS) })

            // Options that do not parse fail before the browser is asked.
            assertEquals(AuthProblem.PasskeyRejected, problemOf { BrowserCredentials().getPasskey("{") })
        }

    @Test
    fun credentialComesBackAsJson() =
        runTest {
            resolveWith("""{"id":"abc"}""")

            assertEquals("""{"id":"abc"}""", BrowserCredentials().getPasskey(REQUEST_OPTIONS))
        }

    private suspend fun problemOf(block: suspend () -> Unit): AuthProblem =
        assertFailsWith<AuthException> { block() }.problem
}

private const val REQUEST_OPTIONS = """{"challenge":"AAAA","rpId":"localhost","userVerification":"required"}"""

private const val CREATION_OPTIONS =
    """{"challenge":"AAAA","rp":{"id":"localhost","name":"Braindance"},""" +
        """"user":{"id":"AAAA","name":"ann@example.com","displayName":"Ann"},""" +
        """"pubKeyCredParams":[{"type":"public-key","alg":-7}]}"""

private fun rejectWith(name: String): Unit =
    js(
        "(function () { var reject = function () { return Promise.reject(new DOMException('stub', name)); };" +
            " Object.defineProperty(navigator.credentials, 'get', { value: reject, configurable: true });" +
            " Object.defineProperty(navigator.credentials, 'create', { value: reject, configurable: true }); })()",
    )

private fun resolveWith(json: String): Unit =
    js(
        "(function () { var c = { toJSON: function () { return JSON.parse(json); } };" +
            " var resolve = function () { return Promise.resolve(c); };" +
            " Object.defineProperty(navigator.credentials, 'get', { value: resolve, configurable: true });" +
            " Object.defineProperty(navigator.credentials, 'create', { value: resolve, configurable: true }); })()",
    )

private fun restoreCredentials(): Unit =
    js("(function () { delete navigator.credentials.get; delete navigator.credentials.create; })()")
