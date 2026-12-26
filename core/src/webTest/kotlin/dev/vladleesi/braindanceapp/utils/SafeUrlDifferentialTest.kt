// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.data.auth.isProviderSignInUrl
import org.w3c.dom.url.URL
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Ktor's parser decides whether a link is allowed, and then the browser opens it with its own parser. Whatever the
 * allowlists accept must mean the same to the browser: an `https` page without credentials on a host, and for sign-in
 * one of the providers' hosts. Runs in Chrome.
 */
class SafeUrlDifferentialTest {
    @Test
    fun knownParserTricksMeanTheSameToTheBrowser() {
        assertAgree(tricks.mapNotNull(::disagreement), "fixed corpus")
    }

    @Test
    fun generatedLinksMeanTheSameToTheBrowser() {
        val random = Random(SEED)
        assertAgree(List(ATTEMPTS) { generated(random) }.mapNotNull(::disagreement), "seed $SEED")
    }

    private fun assertAgree(
        problems: List<String>,
        source: String,
    ) {
        assertTrue(problems.isEmpty(), "$source, ${problems.size} links:\n" + problems.distinct().joinToString("\n"))
    }

    /** What the browser reads differently in [link] than the allowlists do, or null when they agree. */
    private fun disagreement(link: String): String? {
        val shown = "\"" + link.encodeControls() + "\""
        val safe = link.toSafeExternalUrl() ?: return null
        val url = browserUrl(safe) ?: return "$shown is accepted, but the browser cannot open it"
        return when {
            url.protocol != "https:" -> "$shown opens ${url.protocol}"
            url.username.isNotEmpty() || url.password.isNotEmpty() -> "$shown carries credentials"
            url.hostname.isEmpty() -> "$shown has no host"
            link.isProviderSignInUrl() && url.hostname !in providerHosts -> "$shown signs in at ${url.hostname}"
            else -> null
        }
    }

    private fun browserUrl(link: String): URL? =
        try {
            URL(link)
        } catch (_: Throwable) {
            null
        }

    /** A link made of the characters parsers disagree on, around the providers' hosts and another site's. */
    private fun generated(random: Random): String =
        buildString {
            append(schemes.random(random))
            repeat(random.nextInt(1, 9)) { append(pieces.random(random)) }
        }

    private fun String.encodeControls() = replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private companion object {
        const val SEED = 20261208
        const val ATTEMPTS = 2000
        val providerHosts = setOf("accounts.google.com", "appleid.apple.com")
        val schemes = listOf("https://", "https://", "https://", "HTTPS://", "https:/", "https:\\\\", " https://")
        val pieces =
            listOf(
                "accounts.google.com",
                "appleid.apple.com",
                "evil.example",
                "@",
                "/",
                "\\",
                "?",
                "#",
                ":",
                ".",
                "%",
                "%40",
                "%2e",
                "\t",
                "\n",
                "443",
                "a",
            )
        val tricks =
            listOf(
                "https://accounts.google.com/o/oauth2/v2/auth",
                "https://evil.example\\@accounts.google.com/",
                "https://evil.example\\.accounts.google.com/",
                "https://accounts.google.com\\@evil.example/",
                "https://accounts.google.com\\.evil.example/",
                "https://evil.example?@accounts.google.com/",
                "https://evil.example#@accounts.google.com/",
                "https://accounts.google.com#@evil.example/",
                "https://accounts.google.com:443@evil.example/",
                "https://:@accounts.google.com/",
                "https://@accounts.google.com/",
                "https://user@accounts.google.com/",
                "https://accounts.google.com%2f@evil.example/",
                "https://accounts.google.com%40evil.example/",
                "https://evil.example%2f.accounts.google.com/",
                "https://accounts.google.com./",
                "https://ACCOUNTS.GOOGLE.COM/",
                "https://accounts.google.com\t/",
                "https://acc\tounts.google.com/",
                "https://evil.example\t@accounts.google.com/",
                "https://evil.example\n@accounts.google.com/",
                "https:///evil.example/",
                "https:/\\evil.example/",
                "https://\\\\evil.example/",
                "https://accounts.google.com:/",
                "https://accounts.google.com:99999/",
                "https://accounts.google.com:abc/",
                "https://[::1]/",
                "https://0x7f.1/",
                "https://%61ccounts.google.com/",
                "https://a%b/",
                "https://a b/",
                "https://exa<mple/",
                "https://xn--80ak6aa92e.com/",
                "https://аccounts.google.com/",
                " https://accounts.google.com/ ",
                "https://accounts.google.com/\u0000",
            )
    }
}
