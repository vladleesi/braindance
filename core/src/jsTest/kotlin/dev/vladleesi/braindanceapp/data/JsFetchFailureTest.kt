// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data

import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * The error Ktor's JS fetch engine raises when the browser rejects a request: a Kotlin [Error] whose cause is the
 * browser's own error object, which Kotlin/JS passes on unwrapped.
 */
class JsFetchFailureTest {
    @Test
    fun engineFetchErrorIsNetworkFailure() =
        runTest {
            val outcome = safeCall { throw Error("Fail to fetch", browserTypeError()) }

            assertEquals(DataError.Network, assertIs<Outcome.Failure>(outcome).error)
        }

    @Test
    fun theSameMessageWithAKotlinCauseOrNoCauseStillPropagates() =
        runTest {
            assertFailsWith<Error> { safeCall { throw Error("Fail to fetch", IllegalStateException("bug")) } }
            assertFailsWith<Error> { safeCall { throw Error("Fail to fetch", Error("bug")) } }
            assertFailsWith<Error> { safeCall { throw Error("Fail to fetch") } }
        }

    @Test
    fun aBrowserErrorUnderAnotherMessageStillPropagates() =
        runTest {
            assertFailsWith<Error> { safeCall { throw Error("bug", browserTypeError()) } }
        }

    @Test
    fun aRejectedPromiseArrivesAsTheBrowsersOwnErrorObject() =
        runTest {
            val rejection = browserTypeError()

            val thrown = assertFailsWith<Throwable> { Promise.reject(rejection).await<Nothing>() }

            assertSame(rejection, thrown)
            assertEquals("TypeError", thrown.asDynamic().name as String)
        }
}

private fun browserTypeError(): Throwable = js("new TypeError('Failed to fetch')").unsafeCast<Throwable>()
