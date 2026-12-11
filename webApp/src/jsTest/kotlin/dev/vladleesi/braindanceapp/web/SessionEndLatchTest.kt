// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When an Account page counts its session as ended. */
internal class SessionEndLatchTest {
    @Test
    fun readingTheSessionIsNotTheEndOfIt() {
        val latch = SessionEndLatch()

        latch.observe(AuthState.Unknown)
        latch.observe(AuthState.Unknown)
        assertFalse(latch.ended, "Unknown alone")

        latch.observe(AuthState.SignedIn("u"))
        latch.observe(AuthState.SignedIn("u", label = "Ann"))
        assertFalse(latch.ended, "the same account, with its name now known")
    }

    @Test
    fun signingOutEndsItForGood() {
        val latch = SessionEndLatch()
        latch.observe(AuthState.SignedIn("u"))

        latch.observe(AuthState.SignedOut)
        latch.observe(AuthState.SignedIn("u"))

        assertTrue(latch.ended)
    }

    @Test
    fun anotherAccountEndsIt() {
        val latch = SessionEndLatch()
        latch.observe(AuthState.Unknown)
        latch.observe(AuthState.SignedIn("u"))

        latch.observe(AuthState.SignedIn("v"))

        assertTrue(latch.ended)
    }

    @Test
    fun aGuestPageIsEndedAtOnce() {
        val latch = SessionEndLatch()
        latch.observe(AuthState.Unknown)
        latch.observe(AuthState.SignedOut)
        assertTrue(latch.ended)
    }
}
