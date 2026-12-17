// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.browser.window
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Tokens never touch browser storage: the refresh token stays in the backend's HttpOnly cookie, and the access token
 * lives in memory for this page. `localStorage` keeps only a flag that this browser was signed in (and the user ID),
 * so a page load tries a refresh only when one can succeed, instead of a request that fails for every guest.
 *
 * Beside that flag it keeps one more key while signed in: the backend's opaque IDs of the account's passkeys that this
 * browser is known to hold (at most [DevicePasskeys.MAX_IDS], with the user ID they belong to), so Account does not
 * offer to add a second one here. They are not credential IDs, keys, names, or addresses, they are never sent anywhere,
 * and they allow nothing: the backend's exclude list stays the enforcement. Whatever is stored is checked on every
 * read, and a value that is malformed, too large, or another user's is ignored and removed. Every path that ends the
 * session ([clear]), and any sign-in that replaces it, removes both keys. If storage is blocked, nothing is remembered.
 */
class BrowserTokenStore : TokenStore {
    private var memory: StoredSession? = null

    override suspend fun read(): StoredSession? {
        memory?.let { return it }
        val userId = storage { it.getItem(SIGNED_IN_KEY) }
        if (userId == null) {
            // Signed out in another tab: what this browser remembered about the passkeys goes with it.
            storage { it.removeItem(PASSKEYS_KEY) }
            return null
        }
        // No access token yet: the first use refreshes through the cookie.
        return StoredSession(
            userId = userId,
            refreshToken = null,
            accessToken = null,
            accessExpiresAtEpochSeconds = 0,
            passkeyIds = readPasskeyIds(userId),
        )
    }

    override suspend fun write(session: StoredSession) {
        memory = session.copy(refreshToken = null)
        storage { it.setItem(SIGNED_IN_KEY, session.userId) }
        writePasskeyIds(session.userId, session.passkeyIds)
    }

    override suspend fun clear() {
        memory = null
        storage {
            it.removeItem(SIGNED_IN_KEY)
            it.removeItem(PASSKEYS_KEY)
        }
    }

    private fun readPasskeyIds(userId: String): List<String> {
        val raw = storage { it.getItem(PASSKEYS_KEY) } ?: return emptyList()
        val stored =
            if (raw.length > MAX_STORED_LENGTH) {
                null
            } else {
                try {
                    Json.decodeFromString<StoredPasskeys>(raw)
                } catch (
                    @Suppress("SwallowedException") error: IllegalArgumentException,
                ) {
                    null
                }
            }
        if (stored == null || stored.userId != userId) {
            storage { it.removeItem(PASSKEYS_KEY) }
            return emptyList()
        }
        return DevicePasskeys.sanitize(stored.ids)
    }

    private fun writePasskeyIds(
        userId: String,
        ids: List<String>,
    ) {
        val valid = DevicePasskeys.sanitize(ids)
        storage {
            if (valid.isEmpty()) {
                it.removeItem(PASSKEYS_KEY)
            } else {
                it.setItem(PASSKEYS_KEY, Json.encodeToString(StoredPasskeys(userId, valid)))
            }
        }
    }

    private fun <T> storage(block: (org.w3c.dom.Storage) -> T): T? =
        // Storage can be blocked (private modes, embedded frames); sign-in then lasts for this page only.
        runCatching { block(window.localStorage) }
            .onFailure { BLogger.warning(throwable = it, message = "Sign-in will not be remembered in this browser") }
            .getOrNull()

    @Serializable
    private data class StoredPasskeys(
        @SerialName("u") val userId: String,
        val ids: List<String>,
    )

    companion object {
        private const val SIGNED_IN_KEY = "braindance.signedIn"
        private const val PASSKEYS_KEY = "braindance.passkeys"

        // 20 IDs of at most 64 characters, the user ID, and the JSON around them fit well within this.
        private const val MAX_STORED_LENGTH = 2048

        /** What the browser remembers right now about being signed in. Reads storage and writes nothing. */
        fun signedInMarker(): SignedInMarker =
            try {
                window.localStorage.getItem(SIGNED_IN_KEY)?.let(SignedInMarker::User) ?: SignedInMarker.Absent
            } catch (
                @Suppress("SwallowedException", "TooGenericExceptionCaught") error: Throwable,
            ) {
                // A blocked store throws when it is touched, and says nothing about whether anyone is signed in.
                SignedInMarker.Unreadable
            }
    }
}

/** The signed-in flag in the browser's storage, as read once. */
sealed interface SignedInMarker {
    /** The browser remembers [userId] as signed in. */
    data class User(
        val userId: String,
    ) : SignedInMarker

    /** The browser remembers nobody: the session ended here or in another tab. */
    data object Absent : SignedInMarker

    /** Storage is blocked, so the flag can be neither read nor trusted. */
    data object Unreadable : SignedInMarker
}
