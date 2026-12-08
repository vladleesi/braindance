// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * A signed-in session as kept on the device. [refreshToken] is null on the web, where the refresh token lives only in
 * the backend's HttpOnly cookie; [accessToken] is null until the first refresh there.
 */
@Serializable
data class StoredSession(
    val userId: String,
    val refreshToken: String?,
    val accessToken: String?,
    val accessExpiresAtEpochSeconds: Long,
    /**
     * How the account is named on screen (display name or first address), so a launch can show it before the network
     * answers. Kept only where the store is encrypted (the Android Keystore, the iOS Keychain), never in the browser,
     * and gone with the session. Older stored sessions have none.
     */
    val label: String? = null,
    /**
     * The backend's IDs of the passkeys this device is known to hold, so Account can stop offering a second one (see
     * [DevicePasskeys]). Stored where the session is, so it goes with it. Older stored sessions have none.
     */
    val passkeyIds: List<String> = emptyList(),
)

/** Where the session lives: Android Keystore-encrypted DataStore, the iOS Keychain, or memory on the web. */
interface TokenStore {
    suspend fun read(): StoredSession?

    suspend fun write(session: StoredSession)

    suspend fun clear()
}

/** Whether the app has a session. [Unknown] lasts until the store has been read once. */
sealed interface AuthState {
    data object Unknown : AuthState

    data object SignedOut : AuthState

    data class SignedIn(
        val userId: String,
        /** The account's name as remembered on this device, if it is. */
        val label: String? = null,
    ) : AuthState
}

/** Runs a refresh so that no other refresh of the same session runs at once, including in other browser tabs. */
interface RefreshLock {
    suspend fun <T> withLock(block: suspend () -> T): T

    companion object {
        /** Apps run one process per session, so the in-process mutex is enough. */
        val None =
            object : RefreshLock {
                override suspend fun <T> withLock(block: suspend () -> T): T = block()
            }
    }
}

/**
 * Owns the session: hands out a valid access token, refreshes it at most once at a time, and signs out when the
 * backend refuses the refresh token.
 *
 * The backend rotates refresh tokens on every use and treats a second use as theft, ending the whole session. So a
 * refresh is never retried and never runs twice at once: [mutex] serializes callers in this process and [refreshLock]
 * across browser tabs, and a caller that waited re-checks whether the token it saw has already been replaced.
 */
class SessionManager(
    private val remote: AuthRemote,
    private val store: TokenStore,
    private val refreshLock: RefreshLock = RefreshLock.None,
    private val clock: Clock = Clock.System,
    /** Called whenever the session ends on this device, so what was cached for the account goes with it. */
    private val onEnded: () -> Unit = {},
) : AccessTokenSource {
    private val mutex = Mutex()
    private val loadMutex = Mutex()
    private var session: StoredSession? = null
    private var loaded = false
    private val mutableState = MutableStateFlow<AuthState>(AuthState.Unknown)

    val state: StateFlow<AuthState> = mutableState.asStateFlow()

    /** Reads the stored session once; later calls return at once. */
    suspend fun restore() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            // Whatever was stored is checked on the way in: an unreadable ID list is dropped, never trusted.
            session = store.read()?.let { it.copy(passkeyIds = DevicePasskeys.sanitize(it.passkeyIds)) }
            loaded = true
            publish()
        }
    }

    /**
     * A usable access token, refreshing first when it expires within [EXPIRY_MARGIN]; null when signed out. Throws
     * [AuthException] with [AuthProblem.Network] when a needed refresh cannot reach the backend.
     */
    override suspend fun accessToken(): String? {
        restore()
        val current = session ?: return null
        val token = current.accessToken
        if (token != null && current.isFresh()) return token
        return refresh(stale = token)
    }

    /**
     * Called when the backend refused [rejected] as expired or revoked: refreshes unless another caller already
     * replaced it, and returns the new token, or null when the session has ended.
     */
    override suspend fun refreshAfterRejection(rejected: String): String? = refresh(stale = rejected)

    /** Keeps the tokens of a completed sign-in. */
    suspend fun signedIn(tokens: TokenResponse) {
        mutex.withLock {
            // A new sign-in is a new session: nothing cached for the last one may carry over.
            onEnded()
            val next = tokens.toStoredSession(previousRefreshToken = null)
            store.write(next)
            session = next
            loaded = true
            publish()
        }
    }

    /**
     * Browsers back from a provider or a second factor: the backend has just set the refresh cookie, which nothing on
     * the page can read, so one refresh tells whether it holds a session. Returns whether it did.
     */
    suspend fun adoptCookieSession(): Boolean =
        mutex.withLock {
            val previous = session
            val pending =
                StoredSession(userId = "", refreshToken = null, accessToken = null, accessExpiresAtEpochSeconds = 0)
            loaded = true
            try {
                refreshLock.withLock { rotate(pending) } != null
            } catch (error: AuthException) {
                session = previous
                throw error
            }
        }

    /**
     * Remembers how [userId]'s account is named, for the next launch. Ignored for any other user, and when nothing
     * changed, so a refresh of the page does not rewrite the encrypted file.
     */
    suspend fun rememberLabel(
        userId: String,
        label: String?,
    ) {
        mutex.withLock {
            val current = session ?: return@withLock
            if (current.userId != userId || current.label == label) return@withLock
            val next = current.copy(label = label)
            store.write(next)
            session = next
            publish()
        }
    }

    /** The passkeys [userId]'s account is known to hold on this device. None for any other user. */
    fun devicePasskeyIds(userId: String): List<String> = session?.takeIf { it.userId == userId }?.passkeyIds.orEmpty()

    /**
     * Changes the remembered passkey IDs of [userId], which must be the signed-in user: the new list is [change] of the
     * current one, checked by [DevicePasskeys.sanitize]. Nothing is written when it comes out the same.
     */
    suspend fun updateDevicePasskeys(
        userId: String,
        change: (List<String>) -> List<String>,
    ) {
        mutex.withLock {
            val current = session ?: return@withLock
            if (current.userId != userId) return@withLock
            val ids = DevicePasskeys.sanitize(change(current.passkeyIds))
            if (ids == current.passkeyIds) return@withLock
            val next = current.copy(passkeyIds = ids)
            store.write(next)
            session = next
        }
    }

    /** Forgets the session on this device. The caller has already told the backend, or the backend ended it. */
    suspend fun signedOut() {
        mutex.withLock { forget() }
    }

    /** The refresh token to send when signing out (null on the web, where the cookie carries it). */
    internal fun currentRefreshToken(): String? = session?.refreshToken

    private suspend fun refresh(stale: String?): String? =
        mutex.withLock {
            restore()
            val current = session ?: return@withLock null
            val token = current.accessToken
            // Another caller refreshed while this one waited.
            if (token != null && token != stale && current.isFresh()) return@withLock token
            refreshLock.withLock { rotate(current) }
        }

    private suspend fun rotate(current: StoredSession): String? =
        when (val outcome = remote.refresh(current.refreshToken)) {
            is RefreshOutcome.Rotated -> {
                val next =
                    outcome.tokens.toStoredSession(
                        previousRefreshToken = current.refreshToken,
                        previous = current,
                    )
                store.write(next)
                session = next
                publish()
                next.accessToken
            }
            RefreshOutcome.Refused -> {
                forget()
                null
            }
        }

    private suspend fun forget() {
        store.clear()
        session = null
        loaded = true
        onEnded()
        publish()
    }

    private fun publish() {
        mutableState.value = session?.let { AuthState.SignedIn(it.userId, it.label) } ?: AuthState.SignedOut
    }

    private fun StoredSession.isFresh(): Boolean =
        clock.now() + EXPIRY_MARGIN < Instant.fromEpochSeconds(accessExpiresAtEpochSeconds)

    private fun TokenResponse.toStoredSession(
        previousRefreshToken: String?,
        previous: StoredSession? = null,
    ) = StoredSession(
        userId = userId,
        // Browsers never see the refresh token; keep what the app had only if the backend sent none.
        refreshToken = refreshToken ?: previousRefreshToken,
        accessToken = accessToken,
        accessExpiresAtEpochSeconds = (clock.now() + expiresIn.seconds).epochSeconds,
        // The same person keeps their remembered name across a refresh; anyone else starts without one.
        label = previous?.label?.takeIf { previous.userId == userId },
        passkeyIds = previous?.passkeyIds?.takeIf { previous.userId == userId }.orEmpty(),
    )

    companion object {
        /** Refresh this long before expiry, so a token never expires between sending and the backend checking it. */
        val EXPIRY_MARGIN = 30.seconds
    }
}

/** How a refresh ended. Network failures are thrown as [AuthException] instead, and keep the session. */
sealed interface RefreshOutcome {
    data class Rotated(
        val tokens: TokenResponse,
    ) : RefreshOutcome

    /** The refresh token is expired, revoked, or was reused: the session is over. */
    data object Refused : RefreshOutcome
}
