// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProviderUrlTest {
    @Test
    fun onlyTheProvidersOwnHttpsPagesAreFollowed() {
        assertTrue("https://accounts.google.com/o/oauth2/v2/auth?client_id=x&state=y".isProviderSignInUrl())
        assertTrue("https://appleid.apple.com/auth/authorize?client_id=x".isProviderSignInUrl())
    }

    @Test
    fun anythingElseIsRefused() {
        listOf(
            "http://accounts.google.com/o/oauth2/v2/auth",
            "https://accounts.google.com.evil.example/o/oauth2/v2/auth",
            "https://evil.example/?next=https://accounts.google.com/",
            "https://user:pass@accounts.google.com/",
            "https://accounts.google.com@evil.example/",
            "javascript:alert(1)",
            "//accounts.google.com/o/oauth2/v2/auth",
            "https://evil.example/accounts.google.com",
            "",
        ).forEach { assertFalse(it.isProviderSignInUrl(), it) }
    }

    @Test
    fun aMissingThingIsItsOwnProblem() {
        assertEquals(AuthProblem.NotFound, AuthProblem.fromCode(status = 404, code = "not_found"))
        assertEquals(AuthProblem.NotFound, AuthProblem.fromCode(status = 404, code = null))
    }
}
