// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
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
    fun securityReadsTheSameMarkersAsTheEarlierAccountAddress() {
        open("/settings/security?linked=google")

        assertEquals(BrowserAuthReturn.AccountReturn.Linked("google"), consumeBrowserAuthReturn())
        assertEquals("/settings/security", address())
        assertNull(consumeBrowserAuthReturn(), "a reload at the cleaned address finds nothing")

        open("/settings/security?link_error=identity_in_use")

        assertEquals(
            BrowserAuthReturn.AccountReturn.LinkFailed(AuthProblem.IdentityInUse),
            consumeBrowserAuthReturn(),
        )
        assertEquals("/settings/security", address())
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
    fun theConnectMarkersAreIgnoredAnywhereButWhereAConnectReturns() {
        listOf(
            "/?linked=google",
            "/sign-in?linked=google",
            "/profile?link_error=identity_in_use",
            "/settings?linked=google",
            "/settings/profile?link_error=identity_in_use",
            "/settings/appearance?linked=google",
            "/u/ann?linked=google",
            "/accounts?linked=google",
        ).forEach {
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
        assertEquals(BrowserAuthReturn.SecondFactor(DefaultSecondFactorMethods), consumeBrowserAuthReturn())
        assertEquals("/", address())

        open("/?auth_error=account_exists")
        assertEquals(BrowserAuthReturn.Failed(AuthProblem.AccountExists), consumeBrowserAuthReturn())
        assertEquals("/", address())
    }

    @Test
    fun theSecondFactorMarkerCarriesTheMethodsAndLeavesACleanAddress() {
        val app = SecondFactorMethod.AuthenticatorApp
        val recovery = SecondFactorMethod.RecoveryCode
        val passkey = SecondFactorMethod.Passkey
        open("/?mfa_required=1&mfa_methods=otp,recovery")
        assertEquals(BrowserAuthReturn.SecondFactor(setOf(app, recovery)), consumeBrowserAuthReturn())
        assertEquals("/", address())
        assertNull(consumeBrowserAuthReturn(), "a reload at the cleaned address finds nothing")

        open("/?mfa_required=1&mfa_methods=otp,recovery,passkey")
        assertEquals(BrowserAuthReturn.SecondFactor(setOf(app, recovery, passkey)), consumeBrowserAuthReturn())
        assertEquals("/", address())

        open("/?mfa_required=1&mfa_methods=sms,otp,otp")
        assertEquals(BrowserAuthReturn.SecondFactor(setOf(app)), consumeBrowserAuthReturn())

        listOf("", "&mfa_methods=", "&mfa_methods=sms", "&mfa_methods=" + "otp,".repeat(40)).forEach {
            open("/?mfa_required=1$it")
            assertEquals(BrowserAuthReturn.SecondFactor(DefaultSecondFactorMethods), consumeBrowserAuthReturn(), it)
            assertEquals("/", address(), "both keys are gone: $it")
        }
    }

    @Test
    fun otherQueryValuesStayBesideTheSecondFactorMarker() {
        open("/?mfa_required=1&mfa_methods=otp,passkey&x=1")

        assertEquals(
            BrowserAuthReturn.SecondFactor(setOf(SecondFactorMethod.AuthenticatorApp, SecondFactorMethod.Passkey)),
            consumeBrowserAuthReturn(),
        )
        assertEquals("/?x=1", address())
    }

    @Test
    fun theMethodsWithoutTheMarkerAreNotReadAndStayInTheAddress() {
        open("/?mfa_methods=otp,recovery,passkey")
        assertNull(consumeBrowserAuthReturn())
        assertEquals("/?mfa_methods=otp,recovery,passkey", address())

        open("/?mfa_required=0&mfa_methods=passkey")
        assertNull(consumeBrowserAuthReturn())
        assertEquals("/?mfa_required=0&mfa_methods=passkey", address())
    }

    @Test
    fun otherQueryValuesAreKept() {
        open("/account?linked=google&x=1")

        consumeBrowserAuthReturn()

        assertEquals("/account?x=1", address())
    }
}
