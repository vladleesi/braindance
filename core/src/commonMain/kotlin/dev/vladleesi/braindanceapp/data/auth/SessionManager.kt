// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
     * How the account is named on screen (the profile's display name, else its username, else the first address), so a
     * launch can show it before the network answers. Kept only where the store is encrypted (the Android Keystore, the
     * iOS Keychain), never in the browser, and gone with the session. Older stored sessions have none, or the name the
     * person signed up with, which the first account read replaces.
     */
    val label: String? = null,
    /**
     * The backend's IDs of the passkeys this device is known to hold, so Account can stop offering a second one (see
     * [DevicePasskeys]). Stored where the session is, so it goes with it. Older stored sessions have none.
     */
    val passkeyIds: List<String> = emptyList(),
) {
    /**
     * Set when this is no session but the record a sign-out leaves behind: a revoke the backend has not confirmed
     * yet, which holds no user ID and the time of the sign-out, in epoch seconds, where a session holds its expiry.
     * [refreshToken] is the token to revoke (null on the web, where the cookie carries it). It is kept where the
     * session was and goes when the revoke lands or has gone unanswered for 30 days.
     */
    val revokeSince: Long? get() = accessExpiresAtEpochSeconds.takeIf { userId.isEmpty() && it > 0 }
}

/** The record of a sign-out whose revoke is not confirmed yet ([StoredSession.revokeSince]). */
internal fun unconfirmedRevoke(
    refreshToken: String?,
    since: Long,
) = StoredSession("", refreshToken, null, since)

/** Where the session lives: Android Keystore-encrypted DataStore, the iOS Keychain, or memory on the web. */
interface TokenStore {
    suspend fun read(): StoredSession?

    /** Stores the session of a sign-in, a cookie adoption, or a replacement: the account it names is now the one. */
    suspend fun write(session: StoredSession)

    suspend fun clear()

    /**
     * What a store that other pages share names as signed in, read fresh. The default is [SharedAccount.NotShared]:
     * a store only this process uses has nobody to disagree with.
     */
    fun sharedAccount(): SharedAccount = SharedAccount.NotShared

    /**
     * Rewrites the session of the account this page already holds (a rotation, a remembered name, passkey IDs). It
     * never changes which account a shared store names: another page may have changed that meanwhile.
     */
    suspend fun update(session: StoredSession) = write(session)

    /** Removes the session only while the store names [userId], so a late ending never clears another account. */
    suspend fun clearIfAccount(userId: String) = clear()

    /**
     * Removes the record of an unconfirmed revoke ([StoredSession.revokeSince]). [clear] removes it too where it shares
     * the session's place, and not on the web, where [clear] leaves the marker so that a reload stays signed out.
     */
    suspend fun clearPendingRevoke() = clear()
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

    override fun sharedAccount(): SharedAccount =
        try {
            inner.sharedAccount()
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            BLogger.warning(message = "The shared session could not be read: ${error::class.simpleName}")
            SharedAccount.Unreadable
        }

    override suspend fun update(session: StoredSession) = guarded { inner.update(session) }

    override suspend fun clearIfAccount(userId: String) = guarded { inner.clearIfAccount(userId) }

    override suspend fun clearPendingRevoke() = guarded { inner.clearPendingRevoke() }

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
 *
 * **One account per browser, and no token handover.** A request is bound to the session that was current when it
 * began ([SessionKey]). A token is handed only to a caller whose key is still the session's, so a request begun for one
 * account never carries the token of an account that signed in later, and a caller that waited for a refresh gets
 * nothing once the session changed. A refresh whose answer names another account hands its token to nobody: the page
 * ends its session, tells its listeners it was replaced ([onReplaced]), and follows the account the browser now holds.
 * Every request that sets or clears the refresh cookie (a sign-in, a sign-out, a refresh) runs under [mutex] and the
 * cross-tab lock, and checks inside them what the shared store names ([TokenStore.sharedAccount]): a sign-in is sent
 * only while it names nobody, and a refresh, a sign-out or an ending only while it names this page's account. Nothing
 * in the lock waits for a request that needs an access token, since the lock is not reentrant. A write about the
 * current account never changes which account the shared store names ([TokenStore.update]).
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
    /**
     * Called, inside the lock and before the state is published, when this page's account was replaced under it: a
     * refresh the cookie answered for another account, a flag that names another account, or a command that was
     * refused for the same reason. The page follows the other account (see [SessionReplacedListener]).
     */
    private val onReplaced: () -> Unit = {},
    /** Lives as long as the app: a sign-out's revoke runs in it, so no screen's end cancels it. */
    private val revokeScope: CoroutineScope = CoroutineScope(SupervisorJob()),
) : AccessTokenSource {
    // A store that fails, such as a Keychain that is locked or lacks its entitlement, reaches callers as the failure
    // they already handle, and never as an exception that ends the app.
    private val guardedStore: TokenStore = GuardedTokenStore(store)
    private val mutex = Mutex()

    /** Held while a revoke is on the wire, so a sign-in never overlaps it. */
    private val revokeLock = Mutex()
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

    /**
     * The identity of the session in this page or process ([SessionKey]). It grows together with every change of
     * identity: a sign-in, a cookie adoption, a sign-out, a refusal, a drop, and a replacement. A rotation of the same
     * account and the first read of the store keep it. Written under [mutex], or by [dropFromMemory].
     */
    @Volatile
    private var generation: Long = 0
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
            // A sign-out whose revoke was not confirmed leaves a record, which is no session: the start signs out and
            // tries the revoke again before anything else, and a browser never reads its cookie as a session.
            val unconfirmed = stored?.takeIf { it.revokeSince != null }
            // A page that dropped its session while the store was read does not take the stored one back.
            if (drops == started) {
                session = stored.takeIf { unconfirmed == null }
                loaded = true
                publish()
                unconfirmed?.let(::revoke)
            }
        }
    }

    /**
     * A usable access token, refreshing first when it expires within [EXPIRY_MARGIN]; null when signed out. Throws
     * [AuthException] with [AuthProblem.Network] when a needed refresh cannot reach the backend.
     */
    override suspend fun accessToken(): String? = accessToken(sessionKey())

    override fun sessionKey(): SessionKey = SessionKey(generation)

    /**
     * A token of the session [boundTo] names, or null when that session is gone: the account signed out, was dropped or
     * replaced, or someone signed in since, whoever it was. A caller that waited is never handed a token of a session
     * that began while it waited.
     */
    override suspend fun accessToken(boundTo: SessionKey): String? {
        restore()
        if (boundTo.generation != generation) return null
        val current = session ?: return null
        val token = current.accessToken
        if (token != null && current.isFresh()) return token
        return refresh(stale = token, key = boundTo)
    }

    /**
     * Called when the backend refused [rejected] as expired or revoked: refreshes unless another caller already
     * replaced it, and returns the new token, or null when the session has ended.
     */
    override suspend fun refreshAfterRejection(rejected: String): String? =
        refreshAfterRejection(rejected, sessionKey())

    /** As above, within the session [boundTo] names only: a session that changed since returns null. */
    override suspend fun refreshAfterRejection(
        rejected: String,
        boundTo: SessionKey,
    ): String? = refresh(stale = rejected, key = boundTo)

    /** Keeps the tokens of a completed sign-in. */
    suspend fun signedIn(tokens: TokenResponse) {
        val started = drops
        mutex.withLock {
            if (drops != started) return@withLock
            storeSignIn(tokens, started)
        }
    }

    /** The part of a sign-in that runs under [mutex]. Returns whether it was kept: a drop meanwhile discards it. */
    private suspend fun storeSignIn(
        tokens: TokenResponse,
        started: Long,
    ): Boolean {
        // A new sign-in is a new session: nothing cached for the last one may carry over.
        onEnded()
        // The same account signing in again keeps the passkey IDs this page remembers for it, and anyone else starts
        // without them (toStoredSession), so a later change of them starts from what the store keeps.
        val next = tokens.toStoredSession(previousRefreshToken = null, previous = session)
        guardedStore.write(next)
        if (drops != started) return false
        generation += 1
        session = next
        pendingRetry = null
        coolDown = null
        loaded = true
        publish()
        return true
    }

    /**
     * Sends a request that completes a sign-in from a page (a password, an emailed code, a passkey, a second factor)
     * and keeps its tokens. It runs under [mutex] and the cross-tab lock, and is sent only when the shared store names
     * no account, cannot be read, or is not shared: a browser holds one account at a time. When another page already
     * holds one, nothing is sent, the page is told it must follow ([onReplaced]), and the result is null. The session
     * and the flag are written before the lock is released, so a second page's completion sees them. A second factor
     * or a failure leaves the session as it was. Nothing in [send] may need an access token.
     */
    suspend fun completeSignIn(send: suspend () -> SignInResponse): SignInResponse? {
        val started = drops
        return mutex.withLock {
            if (drops != started) return@withLock null
            refreshLock.withLock {
                if (drops != started) return@withLock null
                if (guardedStore.sharedAccount() is SharedAccount.Named) {
                    onReplaced()
                    return@withLock null
                }
                beginSignIn()
                val response = send()
                if (response is SignInResponse.Tokens && !storeSignIn(response.tokens, started)) return@withLock null
                response
            }
        }
    }

    /**
     * Browsers: the step before a person is sent to a provider's page, whose return sets the new cookie. It runs
     * under the cross-tab lock, as [completeSignIn] does, so it waits for any revoke that is on the wire in any tab,
     * and the old revoke's answer cannot clear the new cookie. The backend ends the session of the refresh cookie that
     * [start] sends, so [start] runs inside the lock after [mayStartSignIn] has said no other page holds an account:
     * another tab's sign-in cannot complete between the check and the request and lose its session to it. When it
     * returns, the marker of a sign-out that is still unconfirmed is cleared ([beginSignIn]), within the same hold.
     * A [start] that throws leaves the sign-out as it was. It returns null, and the page follows ([onReplaced]), when
     * another page holds an account, and then [start] is not called. Nothing in [start] may need an access token.
     */
    suspend fun beginProviderSignIn(start: suspend () -> String): String? =
        refreshLock.withLock {
            if (!mayStartSignIn()) return@withLock null
            val address = start()
            beginSignIn()
            address
        }

    /**
     * Whether another page of this browser holds an account, so a guest page may not start a sign-in (a provider's
     * page or a passkey prompt). When it does, the page is told to follow and nothing else happens.
     */
    fun mayStartSignIn(): Boolean {
        if (guardedStore.sharedAccount() !is SharedAccount.Named) return true
        onReplaced()
        return false
    }

    /**
     * Whether the shared store still names this page's account (or nobody can say), for a command that needs the
     * session ([signOutEverywhere], deleting the account). When it names another account the page is told to follow
     * and the command must send nothing.
     */
    fun isSessionAccountCurrent(): Boolean {
        val mine = session?.userId ?: return true
        val shared = guardedStore.sharedAccount()
        if (shared !is SharedAccount.Named || shared.userId == mine) return true
        onReplaced()
        return false
    }

    /** The account this page holds, for a command that ends it later bound to that account. */
    val currentUserId: String? get() = session?.userId

    /**
     * Browsers back from a provider or a second factor: the backend has just set the refresh cookie, which nothing on
     * the page can read, so one refresh tells whether it holds a session. Returns what that refresh said about the
     * account, or null when it held no session. It is a new sign-in, so [onEnded] runs before the new session is
     * published, whoever it belongs to.
     */
    suspend fun adoptCookieSession(): AdoptedSession? {
        val started = drops
        return mutex.withLock {
            if (drops != started) return@withLock null
            // A sign-out that is not confirmed yet keeps the cookie from being taken for a session again.
            if (guardedStore.read()?.revokeSince != null) return@withLock null
            val previous = session
            val pending =
                StoredSession(userId = "", refreshToken = null, accessToken = null, accessExpiresAtEpochSeconds = 0)
            loaded = true
            // Someone finishing a sign-in is never held back by an earlier failure.
            coolDown = null
            try {
                val rotation = refreshLock.withLock { rotate(pending, started, startsSession = true) }
                rotation?.let { AdoptedSession(isNewAccount = it.isNewAccount) }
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
            // Only while the shared flag still names this account: another page may hold another one now.
            if (!flagAllows(userId)) return@withLock
            val next = current.copy(label = label)
            guardedStore.update(next)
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
            if (!flagAllows(userId)) return@withLock
            val next = current.copy(passkeyIds = ids)
            guardedStore.update(next)
            if (drops != started) return@withLock
            session = next
        }
    }

    /**
     * Forgets the session on this device, bound to the account it holds now: a shared store is cleared only while it
     * still names that account. The caller has already told the backend, or the backend ended it.
     */
    suspend fun signedOut() {
        mutex.withLock { refreshLock.withLock { forgetBound(session?.userId) } }
    }

    /**
     * Ends the session when it is still [userId]'s, for a feature that learned from an unauthorized answer that the
     * account is gone. Another account, or none, means the feature's work was for a session that has already ended, and
     * nothing is touched. Under [mutex] and the cross-tab lock, like every other ending.
     */
    suspend fun endSessionOf(userId: String) {
        mutex.withLock {
            refreshLock.withLock {
                if (session?.userId == userId) forgetBound(userId)
            }
        }
    }

    /**
     * Signs out at once: this device forgets the session without waiting for the backend, and a record of the revoke
     * is kept ([StoredSession.revokeSince]) while it runs in the background ([revoke]). It runs under [mutex] and the
     * cross-tab lock and checks the shared store inside them. A flag that names another account sends nothing and the
     * page follows ([onReplaced]), since the cookie belongs to that account. A flag that is gone sends nothing: the
     * session already ended in another page. A device with no session has nothing to revoke. It never throws for a
     * store that fails ([endEvenIfTheStoreFails]), since the person has asked to leave.
     */
    suspend fun signOut() {
        mutex.withLock {
            refreshLock.withLock {
                val mine = session?.userId
                when (val shared = guardedStore.sharedAccount()) {
                    is SharedAccount.Named ->
                        if (mine == null || shared.userId != mine) {
                            onReplaced()
                            return@withLock
                        }
                    SharedAccount.None -> {
                        endEvenIfTheStoreFails(mine)
                        return@withLock
                    }
                    SharedAccount.NotShared, SharedAccount.Unreadable -> Unit
                }
                val refreshToken = session?.refreshToken
                endEvenIfTheStoreFails(mine)
                if (mine == null) return@withLock
                val unconfirmed =
                    unconfirmedRevoke(refreshToken, clock.now().epochSeconds)
                // A store that cannot keep the record loses it, and the revoke is still tried while the app runs.
                // The write finishes even when the caller is cancelled (a page that leaves as the session ends),
                // because the store no longer holds the session and the record is what lets the revoke go out.
                try {
                    withContext(NonCancellable) { guardedStore.write(unconfirmed) }
                } catch (error: AuthException) {
                    BLogger.warning(message = "The sign-out record was not kept: ${error.problem::class.simpleName}")
                }
                revoke(unconfirmed)
            }
        }
    }

    /**
     * Ends the session on this device for [signOut]. A store that cannot clear it (a Keychain that is locked, a full
     * disk) does not keep the person signed in or end the app: the session ends in memory all the same, the revoke
     * record that follows replaces what the store kept where it can, and the revoke still runs. Only the class of the
     * problem is logged.
     */
    private suspend fun endEvenIfTheStoreFails(userId: String?) {
        try {
            forgetBound(userId)
        } catch (error: AuthException) {
            val problem = error.problem::class.simpleName
            BLogger.warning(message = "Signed out with the stored session left behind: $problem")
            endLocally()
        }
    }

    /**
     * A browser's person who starts a sign-in leaves a sign-out that is still unconfirmed behind: its marker is cleared
     * here, before the request that sets the new cookie, and no attempt of the old revoke can run after it, since each
     * attempt waits for [revokeLock] and finds the marker gone. An app's pending revoke has a token of its own and
     * goes on.
     */
    private suspend fun beginSignIn() {
        revokeLock.withLock {
            if (guardedStore.read()?.let { it.revokeSince != null && it.refreshToken == null } == true) {
                guardedStore.clearPendingRevoke()
            }
        }
    }

    /**
     * Tells the backend in the background that [unconfirmed]'s session is over: now, then after about 5 seconds, 30
     * seconds and 5 minutes, each with jitter, and then no more until the app starts again. It stops when the backend
     * answers, or says the session is unknown or over, and clears the record. Any other answer keeps the record until
     * the session would have expired on the backend, after 30 idle days. A browser's revoke ends when the marker is
     * gone: another page's attempt or a new sign-in cleared it.
     */
    private fun revoke(unconfirmed: StoredSession) {
        val since = checkNotNull(unconfirmed.revokeSince)
        // The handler is a backstop: no failure of a store or a request in here ends the app.
        revokeScope.launch(revokeFailure) {
            for (pause in REVOKE_PAUSES) {
                delay((pause * (REVOKE_JITTER_FLOOR + Random.nextDouble())).toLong())
                if (revokeAttempt(unconfirmed, since)) return@launch
            }
        }
    }

    /**
     * One attempt, which is over when it returns true: the backend answered, said the session is unknown or over, the
     * record is gone or is another's, or 30 days have passed. It runs under the cross-tab lock and then [revokeLock],
     * in the order a sign-in takes them, so a sign-in in any tab waits for a revoke that is on the wire, and the
     * record is checked inside them. A store that fails keeps the record and the attempt is tried again later.
     */
    private suspend fun revokeAttempt(
        unconfirmed: StoredSession,
        since: Long,
    ): Boolean =
        try {
            refreshLock.withLock {
                revokeLock.withLock {
                    val mine = guardedStore.read()?.revokeSince == since
                    when {
                        clock.now().epochSeconds - since > REVOKE_EXPIRY_SECONDS -> {
                            if (mine) guardedStore.clearPendingRevoke()
                            true
                        }
                        // A browser's record is the cookie's: without it there is nothing of the old session to revoke.
                        unconfirmed.refreshToken == null && !mine -> true
                        else -> {
                            val answered =
                                try {
                                    remote.logout(unconfirmed.refreshToken)
                                    true
                                } catch (error: AuthException) {
                                    error.problem == AuthProblem.SessionEnded || error.problem == AuthProblem.NotFound
                                }
                            if (answered && guardedStore.read()?.revokeSince == since) guardedStore.clearPendingRevoke()
                            answered
                        }
                    }
                }
            }
        } catch (
            @Suppress("SwallowedException") error: AuthException,
        ) {
            false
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
        generation += 1
        session = null
        pendingRetry = null
        coolDown = null
        loaded = true
        onEnded()
        publish()
    }

    /** The refresh token to send when signing out (null on the web, where the cookie carries it). */
    internal fun currentRefreshToken(): String? = session?.refreshToken

    private suspend fun refresh(
        stale: String?,
        key: SessionKey,
    ): String? {
        val asked = currentCoroutineContext()[PersonAsked.Key] != null
        // Read before waiting, so a pause left by a refresh this call waited for counts as newer than the call.
        val pausesBefore = pauses
        val started = drops
        return mutex.withLock {
            restore()
            // The session changed while this call waited: a token of the session that began since is not its to take.
            if (key.generation != generation) return@withLock null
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
            refreshLock.withLock {
                // Another tab may have signed in another account while this one waited for the lock. Its cookie is
                // the one a refresh would send, so nothing is sent: this page's account is gone.
                val shared = guardedStore.sharedAccount()
                if (shared is SharedAccount.Named && shared.userId != current.userId) {
                    if (drops == started) endReplaced()
                    return@withLock null
                }
                // Nobody is signed in any more: another tab signed out, and its cookie may be waiting for a revoke.
                if (shared === SharedAccount.None) {
                    if (drops == started) endLocally()
                    return@withLock null
                }
                rotate(current, started)?.accessToken
            }
        }
    }

    /**
     * The page's session was replaced by another account's. Nothing is kept in memory, and the page is told before the
     * state is published, once, so it can load again as the account the browser now holds.
     */
    private fun endReplaced() {
        generation += 1
        session = null
        pendingRetry = null
        coolDown = null
        loaded = true
        onEnded()
        onReplaced()
        publish()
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
    ): Rotation? =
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
                    // A refresh the cookie answers for another account changes whose session this is: its token goes
                    // to nobody (D23), and this page holds no session. A sign-in by cookie is a new session.
                    val replaced = !startsSession && current.userId.isNotEmpty() && current.userId != next.userId
                    if (startsSession || replaced) onEnded()
                    // A new account is written (the flag follows the cookie). The same account is only rewritten,
                    // which never changes which account another page's flag names.
                    // A replaced session keeps no token of the other account, in the store's memory either.
                    if (replaced) {
                        guardedStore.write(next.copy(accessToken = null, accessExpiresAtEpochSeconds = 0))
                    } else if (startsSession) {
                        guardedStore.write(next)
                    } else {
                        guardedStore.update(next)
                    }
                    if (drops != started) return@withContext null
                    if (replaced) {
                        generation += 1
                        session = null
                        pendingRetry = null
                        coolDown = null
                        loaded = true
                        onReplaced()
                        publish()
                        return@withContext null
                    }
                    if (startsSession) generation += 1
                    session = next
                    pendingRetry = null
                    coolDown = null
                    publish()
                    // `new_user` is read only where a sign-in starts the session: no other refresh can report it.
                    val isNewAccount = startsSession && outcome.tokens.newUser == true
                    next.accessToken?.let { token -> Rotation(token, isNewAccount) }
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

    /** A refusal: the cookie it sent is dead, so the store is cleared whatever account it names (E3). */
    private suspend fun forget() {
        guardedStore.clear()
        endLocally()
    }

    /** Ends the session by the person or a feature: a shared store is cleared only while it names [userId]. */
    private suspend fun forgetBound(userId: String?) {
        if (userId == null) guardedStore.clear() else guardedStore.clearIfAccount(userId)
        endLocally()
    }

    private fun endLocally() {
        generation += 1
        session = null
        pendingRetry = null
        coolDown = null
        loaded = true
        onEnded()
        publish()
    }

    /** Whether the shared store still names [userId], or nobody else can say. A name that differs forbids a write. */
    private fun flagAllows(userId: String): Boolean =
        when (val shared = guardedStore.sharedAccount()) {
            is SharedAccount.Named -> shared.userId == userId
            SharedAccount.None -> false
            SharedAccount.NotShared, SharedAccount.Unreadable -> true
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
        /** The pauses before the attempts of a revoke, in milliseconds, spread by jitter. */
        private val REVOKE_PAUSES = longArrayOf(0, 5_000, 30_000, 300_000)

        /** Jitter scales each pause by 0.5 up to 1.5. */
        private const val REVOKE_JITTER_FLOOR = 0.5

        /** Logs the class of what ended a revoke and nothing else, never a token. */
        private val revokeFailure =
            CoroutineExceptionHandler { _, error ->
                BLogger.warning(message = "The sign-out revoke failed: ${error::class.simpleName}")
            }

        /** An idle session expires after 30 days, and a revoke that has not landed by then is dropped. */
        private const val REVOKE_EXPIRY_SECONDS = 30L * 24 * 60 * 60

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

/** What a refresh that stored a session hands back: the access token, and for a sign-in whether it made the account. */
private class Rotation(
    val accessToken: String,
    val isNewAccount: Boolean,
)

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
