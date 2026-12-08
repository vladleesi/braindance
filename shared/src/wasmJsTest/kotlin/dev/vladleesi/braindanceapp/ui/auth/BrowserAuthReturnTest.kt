// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import kotlinx.browser.window
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowserAuthReturnTest {
    private val start = window.location.pathname + window.location.search + window.location.hash

    @AfterTest
    fun restoreAddress() {
        window.history.replaceState(null, "", start)
    }

    private fun open(address: String) = window.history.replaceState(null, "", address)

    private fun address() = window.location.pathname + window.location.search

    @Test
    fun theAccountPageReadsALinkedMarkerOnceAndDropsItFromTheAddress() {
        open("/account?linked=google")

        assertEquals(BrowserAuthReturn.AccountReturn.Linked("google"), consumeBrowserAuthReturn())
        assertEquals("/account", address())
        assertNull(consumeBrowserAuthReturn(), "a reload at the cleaned address finds nothing")
    }

    @Test
    fun aLinkErrorBecomesAProblemTheAccountPageShows() {
        mapOf(
            "identity_in_use" to AuthProblem.IdentityInUse,
            "access_denied" to AuthProblem.Cancelled,
            "account_unavailable" to AuthProblem.Unavailable,
            "provider_error" to AuthProblem.Unavailable,
            "session_ended" to AuthProblem.Expired,
            "invalid_state" to AuthProblem.Expired,
            "invalid_token" to AuthProblem.Expired,
            "unheard-of" to AuthProblem.Expired,
        ).forEach { (code, problem) ->
            open("/account?link_error=$code")

            assertEquals(BrowserAuthReturn.AccountReturn.LinkFailed(problem), consumeBrowserAuthReturn(), code)
            assertEquals("/account", address())
        }
    }

    @Test
    fun theConnectMarkersAreIgnoredAnywhereButTheAccountPage() {
        listOf("/?linked=google", "/sign-in?linked=google", "/profile?link_error=identity_in_use").forEach {
            open(it)

            assertNull(consumeBrowserAuthReturn(), it)
            assertEquals(it, address(), "left alone: $it")
        }
    }

    @Test
    fun signInMarkersStayAsTheyWere() {
        open("/sign-in?complete=1")
        assertEquals(BrowserAuthReturn.Completed, consumeBrowserAuthReturn())
        assertEquals("/sign-in", address())

        open("/?mfa_required=1")
        assertEquals(BrowserAuthReturn.SecondFactor, consumeBrowserAuthReturn())

        open("/?auth_error=account_exists")
        assertEquals(BrowserAuthReturn.Failed(AuthProblem.AccountExists), consumeBrowserAuthReturn())
        assertEquals("/", address())
    }

    @Test
    fun otherQueryValuesAreKept() {
        open("/account?linked=google&x=1")

        consumeBrowserAuthReturn()

        assertEquals("/account?x=1", address())
    }
}
