// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExternalUrlTest {
    @Test
    fun httpsLinksWithAHostAreAllowed() {
        assertEquals("https://store.steampowered.com/app/1", "https://store.steampowered.com/app/1".toSafeExternalUrl())
        assertEquals("HTTPS://www.gog.com/game", " HTTPS://www.gog.com/game ".toSafeExternalUrl())
    }

    @Test
    fun unsafeOrMissingLinksAreRejected() {
        val rejected =
            listOf(
                "javascript:alert(1)",
                " JavaScript:alert(document.cookie)",
                "data:text/html,<script>alert(1)</script>",
                "http://store.steampowered.com/app/1",
                "https://",
                "https://user:secret@evil.example/",
                "//store.steampowered.com/app/1",
                "store.steampowered.com/app/1",
                "",
                "   ",
                null,
            )
        for (link in rejected) {
            assertNull(link.toSafeExternalUrl(), "accepted $link")
        }
    }

    @Test
    fun aHostABrowserRefusesIsRejected() {
        // Found by SafeUrlDifferentialTest: Ktor reads each of these hosts, and a browser opens none of them.
        for (link in listOf(
            "https://a%b/",
            "https://accounts.google.com%40evil.example/",
            "https://exa<mple/",
            "https://example.com.443/",
            "https://.443",
            "https://256.1.1.1/",
        )) {
            assertNull(link.toSafeExternalUrl(), "accepted $link")
        }
        for (link in listOf("https://192.168.0.1/", "https://example.com./", "https://xn--80ak6aa92e.com/")) {
            assertEquals(link, link.toSafeExternalUrl())
        }
    }
}
