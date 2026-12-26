// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import io.ktor.http.URLProtocol
import io.ktor.http.parseUrl

private const val HTTPS_PREFIX = "https://"

// Characters a browser refuses in a host name. Ktor's parser keeps them in the host, so without this check such a
// link would be allowed and then open nothing.
private const val FORBIDDEN_HOST_CHARACTERS = " #%/<>?@\\^|"
private val numericLabel = Regex("[0-9]+|0[xX][0-9a-fA-F]*")
private const val IPV4_PART = "(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])"
private val ipv4Address = Regex("""($IPV4_PART\.){3}$IPV4_PART""")

/**
 * Returns this link when it is safe to open outside the app, otherwise null. Game and giveaway links come from
 * third-party data, so only absolute `https` links with a host and no credentials are allowed; `javascript:`, `data:`,
 * plain `http`, and empty values are rejected. So is a host a browser would refuse (SafeUrlDifferentialTest).
 */
fun String?.toSafeExternalUrl(): String? {
    val candidate = this?.trim()?.takeIf { it.startsWith(HTTPS_PREFIX, ignoreCase = true) } ?: return null
    val url = parseUrl(candidate) ?: return null
    val safe = url.protocol == URLProtocol.HTTPS && url.host.isBrowserHost() && url.user == null
    return candidate.takeIf { safe }
}

private fun String.isBrowserHost(): Boolean {
    if (isEmpty() || any { it in FORBIDDEN_HOST_CHARACTERS }) return false
    // A browser reads a host whose last label is a number as an IPv4 address, and refuses anything but a whole one.
    val host = removeSuffix(".")
    return !numericLabel.matches(host.substringAfterLast('.')) || ipv4Address.matches(host)
}
