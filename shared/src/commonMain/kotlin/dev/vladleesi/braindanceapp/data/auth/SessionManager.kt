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
            session = store.read()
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
                val next = outcome.tokens.toStoredSession(previousRefreshToken = current.refreshToken)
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
        publish()
    }

    private fun publish() {
        mutableState.value = session?.let { AuthState.SignedIn(it.userId) } ?: AuthState.SignedOut
    }

    private fun StoredSession.isFresh(): Boolean =
        clock.now() + EXPIRY_MARGIN < Instant.fromEpochSeconds(accessExpiresAtEpochSeconds)

    private fun TokenResponse.toStoredSession(previousRefreshToken: String?) =
        StoredSession(
            userId = userId,
            // Browsers never see the refresh token; keep what the app had only if the backend sent none.
            refreshToken = refreshToken ?: previousRefreshToken,
            accessToken = accessToken,
            accessExpiresAtEpochSeconds = (clock.now() + expiresIn.seconds).epochSeconds,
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
