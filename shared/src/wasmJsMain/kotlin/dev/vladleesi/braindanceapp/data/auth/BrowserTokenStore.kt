// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.browser.window

/**
 * Tokens never touch browser storage: the refresh token stays in the backend's HttpOnly cookie, and the access token
 * lives in memory for this page. `localStorage` keeps only a flag that this browser was signed in (and the user ID),
 * so a page load tries a refresh only when one can succeed, instead of a request that fails for every guest.
 */
class BrowserTokenStore : TokenStore {
    private var memory: StoredSession? = null

    override suspend fun read(): StoredSession? {
        memory?.let { return it }
        val userId = storage { it.getItem(SIGNED_IN_KEY) } ?: return null
        // No access token yet: the first use refreshes through the cookie.
        return StoredSession(userId = userId, refreshToken = null, accessToken = null, accessExpiresAtEpochSeconds = 0)
    }

    override suspend fun write(session: StoredSession) {
        memory = session.copy(refreshToken = null)
        storage { it.setItem(SIGNED_IN_KEY, session.userId) }
    }

    override suspend fun clear() {
        memory = null
        storage { it.removeItem(SIGNED_IN_KEY) }
    }

    private fun <T> storage(block: (org.w3c.dom.Storage) -> T): T? =
        // Storage can be blocked (private modes, embedded frames); sign-in then lasts for this page only.
        runCatching { block(window.localStorage) }
            .onFailure { BLogger.warning(throwable = it, message = "Sign-in will not be remembered in this browser") }
            .getOrNull()

    private companion object {
        const val SIGNED_IN_KEY = "braindance.signedIn"
    }
}
