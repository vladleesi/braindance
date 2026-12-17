// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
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

/**
 * A [TokenStore] whose failures are [AuthException]s of [AuthProblem.Unavailable]. A store can fail for reasons the app
 * cannot prevent: the iOS Keychain refuses a read before the first unlock or without its entitlement, and a disk can
 * be full. Every caller of the session already handles [AuthException], so none of them ends the process on one. Only
 * the class of the failure is logged. The session is not read as ended: it may come back, and
 * [SessionManager.restore] reads again on the next call.
 */
internal class GuardedTokenStore(
    private val inner: TokenStore,
) : TokenStore {
    override suspend fun read(): StoredSession? = guarded { inner.read() }

    override suspend fun write(session: StoredSession) = guarded { inner.write(session) }

    override suspend fun clear() = guarded { inner.clear() }

    private suspend fun <T> guarded(block: suspend () -> T): T =
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: AuthException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            BLogger.warning(message = "The stored session could not be used: ${error::class.simpleName}")
            throw AuthException(AuthProblem.Unavailable, error)
        }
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
 * The backend rotates refresh tokens on every use and treats a second use of a replaced token as theft, ending the
 * whole session. So a refresh never runs twice at once: [mutex] serializes callers in this process and [refreshLock]
 * across browser tabs, and a caller that waited re-checks whether the token it saw has already been replaced.
 *
 * The answer to a refresh can be lost after the backend has rotated the token: a timeout, a dropped connection, or a
 * gateway error. Each refresh therefore carries a [RefreshRetry] key and attempt number, and is sent again after
 * [retryDelay] when its answer is lost: once after a fast failure, and up to twice after a timeout or a 409, which mean
 * the backend is slow or has already rotated the token. An answer that says when to come back (`Retry-After`) is not
 * retried. The backend accepts a retry for 30 seconds after the first rotation. The key stays in memory, and across
 * refreshes, until a rotation is stored or the session ends.
 *
 * A refresh that failed with the session kept is shared: for [COOL_DOWN] afterwards, or as long as the backend's
 * `Retry-After` asked up to [MAX_COOL_DOWN], every caller gets the same failure and nothing is sent. Callers that were
 * waiting get it as soon as the refresh ends. A stored rotation, a sign-in, a sign-out, and a refusal end the pause,
 * and so does a clock set back before the failure. It lives in memory only.
 *
 * A person who asks again ([PersonAsked]: Try again, or an account command) skips the pause, but only when all three
 * hold: the part of the pause the server asked for (`Retry-After`) is over, and the pause was there before the call
 * began, so a call that waited for a refresh shares its result instead of starting another. Everything else about the
 * refresh is the same, and if it fails, a new pause starts.
 */
class SessionManager(
    private val remote: AuthRemote,
    store: TokenStore,
    private val refreshLock: RefreshLock = RefreshLock.None,
    private val clock: Clock = Clock.System,
    /** Called whenever the session ends on this device, so what was cached for the account goes with it. */
    private val onEnded: () -> Unit = {},
    /**
     * The pause before a refresh is sent again, drawn before each retry ([jitteredRetryDelay]). In browsers the
     * abandoned attempt's fetch is aborted before it ends, so its late answer cannot set a cookie after the retry's.
     */
    private val retryDelay: () -> Duration = { jitteredRetryDelay() },
) : AccessTokenSource {
    // A store that fails, such as a Keychain that is locked or lacks its entitlement, reaches callers as the failure
    // they already handle, and never as an exception that ends the app.
    private val guardedStore: TokenStore = GuardedTokenStore(store)
    private val mutex = Mutex()
    private val loadMutex = Mutex()
    private var session: StoredSession? = null
    private var loaded = false

    /** The retry key of the refresh whose answer this device has not yet stored. Memory only, guarded by [mutex]. */
    private var pendingRetry: RefreshRetry? = null

    /** The last refresh that failed with the session kept, shared until it ends. Memory only, guarded by [mutex]. */
    private var coolDown: CoolDown? = null

    /**
     * How many failed refreshes have started a pause. Written under [mutex], and read without it when a call begins, so
     * a person's call can tell a pause that was there before it from one left by the refresh it waited for.
     */
    @Volatile
    private var pauses: Long = 0

    /**
     * Grows whenever [dropFromMemory] runs, which does not wait for [mutex]. Nothing that began before a drop may set
     * or publish the session after it: a refresh, a sign-in, a stored read, or a write of the label or the passkey IDs
     * that was waiting on the store. Each takes [drops] before it suspends and checks it afterwards.
     */
    @Volatile
    private var drops: Long = 0
    private val mutableState = MutableStateFlow<AuthState>(AuthState.Unknown)

    val state: StateFlow<AuthState> = mutableState.asStateFlow()

    /** Reads the stored session once; later calls return at once. */
    suspend fun restore() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            val started = drops
            // Whatever was stored is checked on the way in: an unreadable ID list is dropped, never trusted.
            val stored = guardedStore.read()?.let { it.copy(passkeyIds = DevicePasskeys.sanitize(it.passkeyIds)) }
            // A page that dropped its session while the store was read does not take the stored one back.
            if (drops == started) {
                session = stored
                loaded = true
                publish()
            }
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
        val started = drops
        mutex.withLock {
            if (drops != started) return@withLock
            // A new sign-in is a new session: nothing cached for the last one may carry over.
            onEnded()
            val next = tokens.toStoredSession(previousRefreshToken = null)
            guardedStore.write(next)
            if (drops != started) return@withLock
            session = next
            pendingRetry = null
            coolDown = null
            loaded = true
            publish()
        }
    }

    /**
     * Browsers back from a provider or a second factor: the backend has just set the refresh cookie, which nothing on
     * the page can read, so one refresh tells whether it holds a session. Returns whether it did. It is a new sign-in,
     * so [onEnded] runs before the new session is published, whoever it belongs to.
     */
    suspend fun adoptCookieSession(): Boolean {
        val started = drops
        return mutex.withLock {
            if (drops != started) return@withLock false
            val previous = session
            val pending =
                StoredSession(userId = "", refreshToken = null, accessToken = null, accessExpiresAtEpochSeconds = 0)
            loaded = true
            // Someone finishing a sign-in is never held back by an earlier failure.
            coolDown = null
            try {
                refreshLock.withLock { rotate(pending, started, startsSession = true) } != null
            } catch (error: AuthException) {
                if (drops == started) session = previous
                throw error
            }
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
        val started = drops
        mutex.withLock {
            val current = session ?: return@withLock
            if (current.userId != userId || current.label == label) return@withLock
            val next = current.copy(label = label)
            guardedStore.write(next)
            if (drops != started) return@withLock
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
        val started = drops
        mutex.withLock {
            val current = session ?: return@withLock
            if (current.userId != userId) return@withLock
            val ids = DevicePasskeys.sanitize(change(current.passkeyIds))
            if (ids == current.passkeyIds) return@withLock
            val next = current.copy(passkeyIds = ids)
            guardedStore.write(next)
            if (drops != started) return@withLock
            session = next
        }
    }

    /** Forgets the session on this device. The caller has already told the backend, or the backend ended it. */
    suspend fun signedOut() {
        mutex.withLock { forget() }
    }

    /**
     * Forgets the session in this page's memory and nothing else: the stored session stays, the backend is not told,
     * and nothing is read from storage again. It is for a page the browser restored from its cache whose account is no
     * longer the one signed in on this device. It cannot suspend, so no request leaves with the old access token once
     * it returns, and what [onEnded] clears goes at once. It does not wait for [mutex], so a refresh already sent is
     * not waited for either: it ends without storing or publishing what it gets, and sends nothing more.
     */
    fun dropFromMemory() {
        drops += 1
        session = null
        pendingRetry = null
        coolDown = null
        loaded = true
        onEnded()
        publish()
    }

    /** The refresh token to send when signing out (null on the web, where the cookie carries it). */
    internal fun currentRefreshToken(): String? = session?.refreshToken

    private suspend fun refresh(stale: String?): String? {
        val asked = currentCoroutineContext()[PersonAsked.Key] != null
        // Read before waiting, so a pause left by a refresh this call waited for counts as newer than the call.
        val pausesBefore = pauses
        val started = drops
        return mutex.withLock {
            restore()
            val current = session ?: return@withLock null
            val token = current.accessToken
            // Another caller refreshed while this one waited.
            if (token != null && token != stale && current.isFresh()) return@withLock token
            coolDown?.let { pause ->
                val now = clock.now()
                if (now < pause.failedAt || now >= pause.until) {
                    coolDown = null
                } else if (!(asked && pause.number <= pausesBefore && pause.serverAllows(now))) {
                    throw pause.failureAt(now, asked)
                }
            }
            refreshLock.withLock { rotate(current, started) }
        }
    }

    /**
     * Sends the refresh, and again after [retryDelay] when its answer was lost, at most [MAX_ATTEMPTS] times in all
     * ([RefreshOutcome.Retryable.patient]). Once sent, it runs to the end even if its caller is cancelled: the backend
     * may already have replaced the token, and only this answer keeps the session. Each attempt still ends at its own
     * timeout, so this takes at most three timeouts and two delays.
     */
    private suspend fun rotate(
        current: StoredSession,
        started: Long,
        startsSession: Boolean = false,
    ): String? =
        withContext(NonCancellable) {
            val retry = pendingRetry ?: RefreshRetry.create().also { pendingRetry = it }
            var sent = 0
            var outcome: RefreshOutcome
            while (true) {
                if (sent > 0) delay(retryDelay())
                // [started] was taken before the caller waited for the mutex and the cross-tab lock, which can
                // suspend, so this also stops a refresh whose session was dropped during either wait.
                if (drops != started) return@withContext null
                outcome = remote.refresh(current.refreshToken, retry.key, retry.next())
                sent++
                if (outcome !is RefreshOutcome.Retryable || !outcome.allows(attempt = sent + 1)) break
            }
            // The page dropped its session while the answer was on its way: it is not this page's to keep.
            if (drops != started) return@withContext null
            when (outcome) {
                is RefreshOutcome.Rotated -> {
                    val next =
                        outcome.tokens.toStoredSession(
                            previousRefreshToken = current.refreshToken,
                            previous = current,
                        )
                    // A sign-in by cookie is a new session, and a refresh the cookie answers for another account
                    // changes whose session this is. Either way nothing cached for the last one may carry over.
                    if (startsSession || current.userId.isNotEmpty() && current.userId != next.userId) onEnded()
                    guardedStore.write(next)
                    if (drops != started) return@withContext null
                    session = next
                    pendingRetry = null
                    coolDown = null
                    publish()
                    next.accessToken
                }
                RefreshOutcome.Refused -> {
                    forget()
                    null
                }
                // The session stays: the next refresh sends the same key with a higher attempt, after the pause.
                is RefreshOutcome.Retryable -> throw pauseAfter(outcome.failure, retryAfter = null)
                is RefreshOutcome.Failed -> throw pauseAfter(outcome.failure, outcome.retryAfter)
            }
        }

    /**
     * Starts the pause after [failure]: [COOL_DOWN], or [retryAfter] when longer, never over [MAX_COOL_DOWN]. The
     * server's part, [retryAfter] up to the same cap, is kept apart, since a person asking again never skips it.
     * Returns the failure as every caller during the pause sees it.
     */
    private fun pauseAfter(
        failure: AuthException,
        retryAfter: Duration?,
    ): AuthException {
        val now = clock.now()
        val server = retryAfter?.coerceAtMost(MAX_COOL_DOWN)
        val length = maxOf(COOL_DOWN, server ?: Duration.ZERO)
        pauses += 1
        val pause =
            CoolDown(failure, now, until = now + length, serverUntil = server?.let { now + it }, number = pauses)
        coolDown = pause
        return pause.failureAt(now, asked = false)
    }

    private suspend fun forget() {
        guardedStore.clear()
        session = null
        pendingRetry = null
        coolDown = null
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

        /** Sends of one refresh, the first included. */
        const val MAX_ATTEMPTS = 3

        /** Sends of one refresh whose answers fail fast: a retry, but no third try. */
        const val MAX_FAST_FAILURE_ATTEMPTS = 2

        /** How long a failed refresh is shared with every caller. */
        val COOL_DOWN = 5.seconds

        /** The longest pause a `Retry-After` can ask for. */
        val MAX_COOL_DOWN = 60.seconds
    }
}

/**
 * A refresh that failed at [failedAt]: until [until], callers get [failure] and nothing is sent. Until [serverUntil],
 * when the server said how long to wait, not even a person asking again sends. [number] orders pauses (see
 * [SessionManager]'s single-flight rule).
 */
private class CoolDown(
    val failure: AuthException,
    val failedAt: Instant,
    val until: Instant,
    val serverUntil: Instant?,
    val number: Long,
) {
    /** Whether the server's part of the pause is over at [now], or there was none. */
    fun serverAllows(now: Instant): Boolean = serverUntil == null || now >= serverUntil

    /**
     * The failure as of [now], a rate limit with the seconds left rounded up: until the server's wait ends for a person
     * who [asked], and until the whole pause ends for anyone else.
     */
    fun failureAt(
        now: Instant,
        asked: Boolean,
    ): AuthException {
        val problem = failure.problem
        if (problem !is AuthProblem.TooManyAttempts || problem.retryAfterSeconds == null) {
            return AuthException(problem, failure)
        }
        val end = serverUntil?.takeIf { asked } ?: until
        val left = (end - now).inWholeMilliseconds
        val seconds = (left + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
        return AuthException(problem.copy(retryAfterSeconds = seconds), failure)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}

/** The shortest pause before a refresh is sent again. */
internal val RETRY_DELAY_FLOOR = 500.milliseconds

/** The most added to [RETRY_DELAY_FLOOR] at random. */
internal val RETRY_DELAY_JITTER = 1_000.milliseconds

/**
 * The pause before a refresh is sent again: [RETRY_DELAY_FLOOR] plus a uniform random part up to
 * [RETRY_DELAY_JITTER], in whole milliseconds, so many clients that failed together do not retry together.
 */
internal fun jitteredRetryDelay(random: Random = Random.Default): Duration =
    RETRY_DELAY_FLOOR + random.nextLong(0, RETRY_DELAY_JITTER.inWholeMilliseconds + 1).milliseconds

/** How one refresh attempt ended. */
sealed interface RefreshOutcome {
    data class Rotated(
        val tokens: TokenResponse,
    ) : RefreshOutcome

    /** The refresh token is expired, revoked, or was reused: the session is over. */
    data object Refused : RefreshOutcome

    /**
     * The answer was lost (a timeout, a dropped connection, an unreadable answer, or a 502, 503, or 504 without
     * `Retry-After`), or the backend answered a newer attempt of this refresh first (409 `refresh_superseded`). Nothing
     * was stored, the session stays, and the same refresh may be sent again with a higher attempt. [patient] for a
     * timeout or a 409, which allow a third attempt: the backend is slow, or has already rotated the token.
     */
    data class Retryable(
        val failure: AuthException,
        val patient: Boolean,
    ) : RefreshOutcome {
        /** Whether attempt number [attempt] of this refresh may follow. */
        fun allows(attempt: Int): Boolean =
            attempt <= if (patient) SessionManager.MAX_ATTEMPTS else SessionManager.MAX_FAST_FAILURE_ATTEMPTS
    }

    /**
     * Any other answer, or one that said when to come back ([retryAfter], from `Retry-After`). The session stays and
     * nothing is sent again in this refresh.
     */
    data class Failed(
        val failure: AuthException,
        val retryAfter: Duration?,
    ) : RefreshOutcome
}
