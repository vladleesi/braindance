// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.Uuid

/**
 * What one sign-up flow sends with its start, every resend, and its verify, so the backend keeps the flow's code apart
 * from every other start for the same address: a code someone else asked for never finishes this sign-up with their
 * password. A key is made once per flow, lives only in memory, and is never stored, logged, shown, or put in an
 * address. The backend takes exactly 43 base64url characters.
 */
internal object SignUpKey {
    /**
     * A new key: 32 bytes from a secure random source, as base64url without padding. They come from two random
     * UUIDs, which leave 244 random bits. `Uuid.random` takes its bits from the platform's cryptographically secure
     * generator, as [RefreshRetry] does: `SecureRandom` on Android, `arc4random_buf` on iOS, and
     * `crypto.getRandomValues` in browsers.
     */
    @OptIn(ExperimentalEncodingApi::class)
    fun create(): String =
        Base64.UrlSafe
            .withPadding(Base64.PaddingOption.ABSENT)
            .encode(Uuid.random().toByteArray() + Uuid.random().toByteArray())
}
