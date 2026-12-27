// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * Whether [address] could be an email address, so an obvious typo is caught before a request goes out. It is not
 * validation: the backend decides, and a code sent to the address is what proves it works. The rules are the ones
 * every real address meets: no spaces or control characters, one `@` with something on each side, a dot in the
 * domain that is not at its edges, and at most 254 characters (RFC 5321).
 */
fun isPlausibleEmail(address: String): Boolean {
    val trimmed = address.trim()
    if (trimmed.length !in MIN_LENGTH..MAX_EMAIL_LENGTH) return false
    if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
    val at = trimmed.indexOf('@')
    if (at <= 0 || at != trimmed.lastIndexOf('@')) return false
    val domain = trimmed.substring(at + 1)
    return '.' in domain && !domain.startsWith('.') && !domain.endsWith('.') && ".." !in domain
}

/** The longest address the backend accepts; fields stop here so a huge paste cannot freeze the page. */
const val MAX_EMAIL_LENGTH = 254

private const val MIN_LENGTH = 6
