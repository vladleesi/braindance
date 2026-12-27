// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlin.uuid.Uuid

/**
 * Lets the backend recognise a refresh that this device sends again because the answer to it was lost. [key] is the
 * same for every attempt and lives only in this process's memory: it is never stored, logged, or shown. [attempt]
 * rises with every send. The backend serves a higher attempt with the same key for 30 seconds after the token's first
 * rotation. It answers an attempt no newer than one it already served with 409 and changes nothing, and refuses every
 * other use of a replaced token as reuse. So the key is worth nothing without the token, and a replaced token nothing
 * without the key.
 */
internal class RefreshRetry private constructor(
    val key: String,
) {
    /** The last attempt number sent, or 0 before the first. */
    var attempt: Int = 0
        private set

    /** Raises the attempt number for the next send and returns it. */
    fun next(): Int = ++attempt

    override fun toString() = "RefreshRetry(attempt=$attempt)"

    companion object {
        /**
         * A new key of 64 hexadecimal characters with 244 random bits, from two random UUIDs. `Uuid.random` takes its
         * bits from the platform's cryptographically secure generator: `SecureRandom` on Android,
         * `arc4random_buf` on iOS, and `crypto.getRandomValues` in browsers.
         */
        fun create(): RefreshRetry = RefreshRetry(Uuid.random().toHexString() + Uuid.random().toHexString())
    }
}
