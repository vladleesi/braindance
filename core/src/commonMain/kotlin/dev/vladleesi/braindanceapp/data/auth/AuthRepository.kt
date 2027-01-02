// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.analytics.LoginMethod
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** An auth call's result: UI state holds these, never wire models or exception text. */
sealed interface AuthResult<out T> {
    data class Success<T>(
        val value: T,
    ) : AuthResult<T>

    data class Failure(
        val problem: AuthProblem,
    ) : AuthResult<Nothing>
}

/** Where a first-factor sign-in left off. */
sealed interface SignInStep {
    /**
     * Signed in. [userId] is the account that signed in, and is set only for a new account ([newUser]), which is the
     * one case that needs it: the username is claimed for exactly that account, whoever is signed in by then.
     */
    data class Done(
        val newUser: Boolean,
        val userId: String? = null,
    ) : SignInStep

    /** [mfaToken] is null in browsers, where a cookie holds the pending sign-in. [methods] are what the account has. */
    data class SecondFactor(
        val mfaToken: String?,
        val methods: Set<SecondFactorMethod>,
    ) : SignInStep
}

enum class SecondFactorMethod {
    AuthenticatorApp,
    RecoveryCode,
    Passkey,
}

/** The method a second step opens with: the authenticator app when it is offered, else the first in enum order. */
internal fun Set<SecondFactorMethod>.firstToOffer(): SecondFactorMethod =
    if (SecondFactorMethod.AuthenticatorApp in this) {
        SecondFactorMethod.AuthenticatorApp
    } else {
        minByOrNull { it.ordinal } ?: SecondFactorMethod.AuthenticatorApp
    }

/** A credential a provider's SDK returned for the backend's nonce. */
class ProviderCredential(
    val idToken: String,
    /** Apple sends the name only on the first sign-in, and only to the app. */
    val displayName: String? = null,
)

enum class IdentityProvider {
    Google,
    Apple,
    Email,
    Other,
}

data class LinkedIdentity(
    val id: String,
    val provider: IdentityProvider,
    val email: String?,
    val privateEmail: Boolean,
)

data class Account(
    val id: String,
    /**
     * How the account is named: the public profile's display name when it has one, else its username. Null when it has
     * no profile. The name the person signed up with is never here, so no screen can show it.
     */
    val name: String?,
    val identities: List<LinkedIdentity>,
    val authenticatorApp: Boolean,
    val recoveryCodesLeft: Int,
    val passkeys: Int,
    val hasPassword: Boolean,
)

data class DeviceSession(
    val id: String,
    /** The app's device name, or the browser the backend recognized; null when neither is known. */
    val deviceName: String?,
    val userAgent: String?,
    val method: String,
    val lastUsed: Instant?,
    val current: Boolean,
)

data class Passkey(
    val id: String,
    val name: String,
    val createdAt: Instant?,
    val lastUsedAt: Instant?,
    /** Kept in a sync provider (iCloud Keychain, Google Password Manager), so it works on other devices too. */
    val synced: Boolean = false,
    /** A roaming security key (USB, NFC, Bluetooth) rather than a passkey on a phone or computer. */
    val securityKey: Boolean = false,
)

/** A new authenticator app's key, to add by hand or through [otpauthUri]. */
class AuthenticatorKey(
    val secret: String,
    val otpauthUri: String,
)

/** A WebAuthn ceremony: [optionsJson] goes to Credential Manager, AuthenticationServices, or the browser. */
data class PasskeyCeremony(
    val requestId: String,
    val optionsJson: String,
)

/**
 * Sign-in and account operations for the screens. Wraps [AuthRemote] so every call returns an [AuthResult], keeps the
 * session in [SessionManager], and names this device for the session list.
 */
@Suppress("TooManyFunctions")
class AuthRepository(
    private val remote: AuthRemote,
    private val session: SessionManager,
    private val deviceName: DeviceName,
    private val cache: AccountCache = AccountCache(),
    private val clock: Clock = Clock.System,
    /** Told once for each sign-in this page or app completed, after it succeeded. See [reportSignIn]. */
    private val analytics: Analytics,
    /** See [AccountLeftListener]. */
    private val onAccountLeft: (userId: String) -> Unit = {},
) {
    val state: StateFlow<AuthState> = session.state

    /** The last account read; null when none was, or after the session ended. See [AccountCache]. */
    val accountSnapshot: StateFlow<AccountSnapshot?> = cache.snapshot

    private val accountRefresh = Mutex()

    /**
     * The name [profileSaved] last set, for the account read that is running. A read that began before the save answers
     * with the name the backend had then, which would put the old one back, so it uses this one instead. The next read
     * clears it and is trusted again. A save and a read can run on different threads, so the reference is volatile.
     */
    @Volatile
    private var savedName: SavedName? = null

    private class SavedName(
        val userId: String,
        val name: String,
    )

    // How the sign-in that is waiting for its second factor started, until the second factor finishes it.
    private var methodAwaitingSecondFactor: LoginMethod? = null

    suspend fun restore() = session.restore()

    // Sign-in

    /** Native provider sign-in: [credential] asks the platform SDK for an ID token bound to the backend's nonce. */
    suspend fun signInWith(
        provider: NativeProvider,
        credential: suspend (nonce: String) -> ProviderCredential,
    ): AuthResult<SignInStep> =
        result {
            val nonce = remote.nonce().nonce
            val token = credential(nonce)
            completing(provider.loginMethod()) {
                remote.nativeSignIn(provider, token.idToken, nonce, token.displayName, deviceName.get())
            }
        }

    /**
     * Browsers: the provider page to send this tab to; it comes back to [returnTo] signed in. The backend ends the
     * session of the refresh cookie a start carries, so the start is sent inside [SessionManager.beginProviderSignIn],
     * under the cross-tab lock and only while no other page holds an account. A page that finds one follows
     * ([AuthProblem.AccountChanged]).
     */
    suspend fun webSignInUrl(
        provider: NativeProvider,
        returnTo: String,
    ): AuthResult<String> =
        result {
            session.beginProviderSignIn {
                remote.webStart(provider, returnTo).authorizationUrl.takeIf { it.isProviderSignInUrl() }
                    ?: throw AuthException(AuthProblem.Unexpected)
            } ?: throw AuthException(AuthProblem.AccountChanged)
        }

    /**
     * Browsers: the provider page to send this tab to in order to connect [provider] to the signed-in account. It comes
     * back to [returnTo] with the result in the address. Needs a step-up like the native link
     * ([AuthProblem.StepUpRequired]). The address is checked like a sign-in address before anything follows it.
     */
    suspend fun webLinkUrl(
        provider: NativeProvider,
        returnTo: String,
    ): AuthResult<String> =
        result {
            remote.webLinkStart(provider, returnTo).authorizationUrl.takeIf { it.isProviderSignInUrl() }
                ?: throw AuthException(AuthProblem.Unexpected)
        }

    suspend fun passwordSignIn(
        email: String,
        password: String,
    ): AuthResult<SignInStep> =
        result { completing(LoginMethod.Email) { remote.passwordSignIn(email.trim(), password, deviceName.get()) } }

    /**
     * Starts a sign-up: a code goes to [email]. The request holds the address, the password, and the flow's
     * [signUpKey], which a resend and [emailVerify] send again, and nothing else.
     */
    suspend fun emailSignUp(
        email: String,
        password: String,
        signUpKey: String,
    ): AuthResult<Unit> = result { remote.emailSignUp(email.trim(), password, signUpKey) }

    suspend fun emailVerify(
        email: String,
        code: String,
        signUpKey: String,
    ): AuthResult<SignInStep> =
        result {
            completing(LoginMethod.Email) {
                remote.emailVerify(email.trim(), code.digits(), deviceName.get(), signUpKey)
            }
        }

    suspend fun passwordResetStart(email: String): AuthResult<Unit> = result { remote.passwordResetStart(email.trim()) }

    suspend fun passwordReset(
        email: String,
        code: String,
        password: String,
    ): AuthResult<Unit> = result { remote.passwordReset(email.trim(), code.digits(), password) }

    suspend fun passkeySignIn(assert: suspend (optionsJson: String) -> String): AuthResult<SignInStep> =
        result {
            // No ceremony starts, and no prompt opens, in a page that finds another account signed in.
            if (!session.mayStartSignIn()) throw AuthException(AuthProblem.AccountChanged)
            val ceremony = remote.passkeySignInOptions()
            val credential = parseCredential(assert(ceremony.publicKey.toString()))
            completing(LoginMethod.Passkey) {
                remote.passkeySignIn(PasskeyAssertion(ceremony.requestId, credential), deviceName.get())
            }
        }

    // Second factor at sign-in

    suspend fun verifyAuthenticatorCode(
        mfaToken: String?,
        code: String,
    ): AuthResult<SignInStep> =
        result { completing(null) { SignInResponse.Tokens(remote.mfaVerify(mfaToken, code = code.digits())) } }

    suspend fun verifyRecoveryCode(
        mfaToken: String?,
        code: String,
    ): AuthResult<SignInStep> =
        result { completing(null) { SignInResponse.Tokens(remote.mfaVerify(mfaToken, recoveryCode = code.trim())) } }

    suspend fun verifyPasskey(
        mfaToken: String?,
        assert: suspend (optionsJson: String) -> String,
    ): AuthResult<SignInStep> =
        result {
            if (!session.mayStartSignIn()) throw AuthException(AuthProblem.AccountChanged)
            val ceremony = remote.mfaPasskeyOptions(mfaToken)
            val credential = parseCredential(assert(ceremony.publicKey.toString()))
            completing(null) {
                SignInResponse.Tokens(
                    asPasskeyProblem {
                        remote.mfaVerify(
                            mfaToken,
                            passkey = PasskeyAssertion(ceremony.requestId, credential),
                        )
                    },
                )
            }
        }

    /**
     * Browsers returning from a provider: the cookie is set, and a refresh turns it into a signed-in session. Reports a
     * Google sign-in when it did, since Google is the only provider a browser offers (the web facade's
     * `ProviderKind`). A browser that offered Apple would have to learn from the return which provider it was. The
     * first refresh after a callback that made the account answers `new_user: true`, which is a `sign_up`. Any other
     * answer, and an older backend that never says, is a `login`. Nothing is reported when the return gave no session.
     * The fact reaches the event and nothing else, and the result is only whether a session was adopted.
     */
    suspend fun completeBrowserSignIn(): AuthResult<Boolean> =
        result {
            val adopted = session.adoptCookieSession()
            if (adopted != null) reportSignIn(LoginMethod.Google, adopted.isNewAccount)
            adopted != null
        }

    // Sessions

    /**
     * Ends this session on this device at once, and the backend is told in the background (see
     * [SessionManager.signOut]), so no view waits for the network.
     */
    suspend fun signOut() {
        val userId = session.currentUserId
        session.signOut()
        userId?.let(onAccountLeft)
    }

    /** Signs out everywhere. A page whose account is no longer the browser's sends nothing and follows. */
    suspend fun signOutEverywhere(): AuthResult<Unit> =
        result {
            val userId = ownAccountOrFollow()
            remote.logoutEverywhere()
            session.endSessionOf(userId)
            onAccountLeft(userId)
        }

    /** The account of this page if the shared store still names it. Otherwise the page follows and nothing is sent. */
    private fun ownAccountOrFollow(): String {
        val userId = session.currentUserId ?: throw AuthException(AuthProblem.SessionEnded)
        if (!session.isSessionAccountCurrent()) throw AuthException(AuthProblem.AccountChanged)
        return userId
    }

    /**
     * Gets a usable access token before several calls start together, so one refresh serves all of them. Success(false)
     * means there is no session (any more); a revoked session is found here, not by three rejected requests.
     */
    suspend fun prepareSession(): AuthResult<Boolean> = result { session.accessToken() != null }

    /** The cached account, only if it belongs to the person signed in now. */
    fun cachedAccount(): AccountSnapshot? =
        cache.snapshot.value?.takeIf { (state.value as? AuthState.SignedIn)?.userId == it.userId }

    /**
     * Reads the account, its devices, and its passkeys together and caches them. One read at a time: a caller that
     * waited for another gets that result when it is no older than [maxAge], instead of asking again. A signed-in
     * session that is gone comes back as [AuthProblem.SessionEnded], and the cache is already empty. Without [maxAge]
     * it always reads.
     */
    suspend fun refreshAccount(maxAge: Duration? = null): AuthResult<AccountSnapshot> =
        accountRefresh.withLock {
            if (maxAge != null) {
                cachedAccount()
                    ?.takeIf { clock.now() - it.fetchedAt <= maxAge }
                    ?.let { return@withLock AuthResult.Success(it) }
            }
            when (val ready = prepareSession()) {
                is AuthResult.Failure -> return@withLock ready
                is AuthResult.Success -> if (!ready.value) return@withLock AuthResult.Failure(AuthProblem.SessionEnded)
            }
            // Whatever was saved before this point is in what the read is about to answer.
            savedName = null
            coroutineScope {
                val account = async { account() }
                val sessions = async { sessions() }
                val passkeys = async { passkeys() }
                when (val me = account.await()) {
                    is AuthResult.Failure -> me
                    is AuthResult.Success -> readSnapshot(me.value, sessions.await(), passkeys.await())
                }
            }
        }

    /**
     * Builds the snapshot from the three reads. A devices or passkeys read that failed is not an empty list: it keeps
     * the lists last read for this user (none, if there were none), and a snapshot that has one is not cached, so the
     * next screen reads again instead of showing "no passkeys" for up to [maxAge]. A passkeys read that succeeded
     * drops the remembered device passkeys that the account no longer lists.
     */
    private suspend fun readSnapshot(
        read: Account,
        sessions: AuthResult<List<DeviceSession>>,
        passkeys: AuthResult<List<Passkey>>,
    ): AuthResult<AccountSnapshot> {
        // A save that came while the read ran is newer than the read's answer.
        val saved = savedName?.takeIf { it.userId == read.id }
        val account = if (saved == null) read else read.copy(name = saved.name)
        val previous = cachedAccount()?.takeIf { it.userId == account.id }
        val complete = sessions is AuthResult.Success && passkeys is AuthResult.Success
        val snapshot =
            AccountSnapshot(
                account = account,
                sessions = (sessions as? AuthResult.Success)?.value ?: previous?.sessions.orEmpty(),
                passkeys = (passkeys as? AuthResult.Success)?.value ?: previous?.passkeys.orEmpty(),
                fetchedAt = clock.now(),
                passkeysUnread = passkeys is AuthResult.Failure && previous == null,
            )
        // Only for the person still signed in: a sign-out during the read must not refill the cache.
        if ((state.value as? AuthState.SignedIn)?.userId == snapshot.userId) {
            if (complete) {
                cache.put(snapshot)
            } else {
                // The name was read, so an older snapshot that stays must not go on showing the old one.
                cache.update {
                    if (it.userId == account.id) it.copy(account = it.account.copy(name = account.name)) else it
                }
            }
            rememberOnDevice(account, passkeys)
        }
        return AuthResult.Success(snapshot)
    }

    /**
     * Keeps what the read said about this device's passkeys and the account's name for the next launch. A session store
     * that refuses the write, such as a locked Keychain, does not fail the read: the next one writes again.
     */
    private suspend fun rememberOnDevice(
        account: Account,
        passkeys: AuthResult<List<Passkey>>,
    ) {
        try {
            if (passkeys is AuthResult.Success) {
                val listed = passkeys.value.map { it.id }
                session.updateDevicePasskeys(account.id) { DevicePasskeys.prune(it, listed) }
            }
            // The passkeys write above may have let a save through, so the label is chosen only now.
            val label = savedName?.takeIf { it.userId == account.id }?.name ?: account.displayLabel()
            session.rememberLabel(account.id, label)
        } catch (
            @Suppress("SwallowedException") error: AuthException,
        ) {
            BLogger.warning(message = "The account could not be remembered on this device: ${error.problem}")
        }
    }

    /**
     * Shows the name a profile save just set, without reading the account again: the cached account for [userId] (and
     * no other), and the name this device remembers. The name is [displayName] when it is not blank, else [handle], as
     * [Account.name] is. Nothing changes when the save left neither. A session store that refuses the write comes back
     * as a failure, and the cached account has changed by then.
     *
     * Call it only with what the backend answered to a successful save, never from a request that failed or whose
     * answer may carry an older name.
     */
    suspend fun profileSaved(
        userId: String,
        displayName: String?,
        handle: String?,
    ): AuthResult<Unit> =
        result {
            val name = displayName?.takeIf(String::isNotBlank) ?: handle?.takeIf(String::isNotBlank)
            if (name == null) return@result
            // Nothing before the write suspends, so no read can end between choosing the name and keeping it.
            savedName = SavedName(userId, name)
            cache.update { if (it.userId == userId) it.copy(account = it.account.copy(name = name)) else it }
            session.rememberLabel(userId, name)
        }

    /** Changes what the cache holds after a change made on this screen, without reading the account again. */
    fun updateCachedAccount(transform: (AccountSnapshot) -> AccountSnapshot) = cache.update(transform)

    suspend fun account(): AuthResult<Account> = result { remote.account().toAccount() }

    suspend fun sessions(): AuthResult<List<DeviceSession>> = result { remote.sessions().map { it.toDeviceSession() } }

    suspend fun revokeSession(id: String): AuthResult<Unit> = result { remote.revokeSession(id) }

    // Sign-in methods (a step-up may be needed first: AuthProblem.StepUpRequired)

    suspend fun link(
        provider: NativeProvider,
        credential: suspend (nonce: String) -> ProviderCredential,
    ): AuthResult<Unit> =
        result {
            val nonce = remote.nonce().nonce
            remote.link(provider, credential(nonce).idToken, nonce)
        }

    suspend fun unlink(identityId: String): AuthResult<Unit> = result { remote.unlink(identityId) }

    suspend fun stepUpWithCode(code: String): AuthResult<Unit> = result { remote.stepUp(code = code.digits()) }

    suspend fun stepUpWithRecoveryCode(code: String): AuthResult<Unit> =
        result {
            remote.stepUp(recoveryCode = code.trim())
        }

    suspend fun stepUpWithPasskey(assert: suspend (optionsJson: String) -> String): AuthResult<Unit> =
        result {
            val ceremony = remote.stepUpPasskeyOptions()
            val credential = parseCredential(assert(ceremony.publicKey.toString()))
            asPasskeyProblem { remote.stepUp(passkey = PasskeyAssertion(ceremony.requestId, credential)) }
        }

    // Security settings

    suspend fun startAuthenticatorSetup(): AuthResult<AuthenticatorKey> =
        result { remote.totpSetup().let { AuthenticatorKey(it.secret, it.otpauthUri) } }

    suspend fun confirmAuthenticator(code: String): AuthResult<List<String>> =
        result { remote.totpConfirm(code.digits()).recoveryCodes }

    suspend fun turnOffAuthenticator(): AuthResult<Unit> = result { remote.totpDisable() }

    suspend fun newRecoveryCodes(): AuthResult<List<String>> = result { remote.newRecoveryCodes().recoveryCodes }

    suspend fun passkeys(): AuthResult<List<Passkey>> = result { remote.passkeys().map { it.toPasskey() } }

    suspend fun addPasskey(
        create: suspend (optionsJson: String) -> String,
        name: String?,
    ): AuthResult<Passkey> =
        result {
            val ceremony = remote.passkeyRegistrationOptions()
            val credential = parseCredential(create(ceremony.publicKey.toString()))
            remote.registerPasskey(ceremony.requestId, credential, name).toPasskey().also {
                // Made by this device: the next visit to Account knows it already holds one.
                rememberDevicePasskeys(listOf(it.id))
            }
        }

    suspend fun renamePasskey(
        id: String,
        name: String,
    ): AuthResult<Unit> = result { remote.renamePasskey(id, name.trim()) }

    suspend fun removePasskey(id: String): AuthResult<Unit> =
        result {
            remote.deletePasskey(id)
            // The device may no longer hold one: offer adding again. A stale hint only shows a row, nothing more.
            if (id in devicePasskeyIds()) forgetDevicePasskeys()
        }

    /** The account's passkeys this device is known to hold (see [DevicePasskeys]). Empty for anyone else. */
    fun devicePasskeyIds(): List<String> =
        (state.value as? AuthState.SignedIn)?.userId?.let(session::devicePasskeyIds).orEmpty()

    /** Remembers [ids] as held by this device, for the signed-in user. */
    suspend fun rememberDevicePasskeys(ids: Collection<String>) {
        val userId = (state.value as? AuthState.SignedIn)?.userId ?: return
        session.updateDevicePasskeys(userId) { DevicePasskeys.remember(it, ids) }
    }

    private suspend fun forgetDevicePasskeys() {
        val userId = (state.value as? AuthState.SignedIn)?.userId ?: return
        session.updateDevicePasskeys(userId) { emptyList() }
    }

    suspend fun addEmailStart(email: String): AuthResult<Unit> = result { remote.addEmailStart(email.trim()) }

    suspend fun addEmailVerify(
        email: String,
        code: String,
    ): AuthResult<Unit> = result { remote.addEmailVerify(email.trim(), code.digits()) }

    /** Setting or changing the password ends every other session; this one stays signed in. */
    suspend fun setPassword(password: String): AuthResult<Unit> = result { remote.setPassword(password) }

    suspend fun removePassword(): AuthResult<Unit> = result { remote.removePassword() }

    /** Signs out everywhere and erases the account after the returned time unless its owner signs in before then. */
    suspend fun deleteAccount(): AuthResult<Instant?> =
        result {
            val userId = ownAccountOrFollow()
            val eraseAfter = remote.deleteAccount().eraseAfter.toInstantOrNull()
            session.endSessionOf(userId)
            onAccountLeft(userId)
            eraseAfter
        }

    /**
     * Sends a request that completes a sign-in, under the session's lock and only when no other page of this browser
     * holds an account. A refusal for that reason is [AuthProblem.AccountChanged]: nothing was sent, and the page loads
     * again as the account the browser holds.
     */
    private suspend fun completing(
        method: LoginMethod?,
        send: suspend () -> SignInResponse,
    ): SignInStep =
        when (val response = session.completeSignIn(send)) {
            null -> throw AuthException(AuthProblem.AccountChanged)
            is SignInResponse.Tokens -> {
                val newUser = response.tokens.newUser == true
                reportSignIn(method, newUser)
                SignInStep.Done(newUser = newUser, userId = response.tokens.userId.takeIf { newUser })
            }
            is SignInResponse.SecondFactorNeeded -> {
                methodAwaitingSecondFactor = method
                SignInStep.SecondFactor(response.mfaToken, response.methods.mapNotNull(::secondFactorMethod).toSet())
            }
        }

    /**
     * Reports a sign-in that has just been stored, under [method], the way it started: `sign_up` for a new account and
     * `login` for any other. A sign-in that finishes a second factor has no [method] of its own and takes the one that
     * waited for it. With none waiting, the second factor belongs to a browser's return from Google, which is the only
     * provider a browser offers, so it is Google. Offering Apple in browsers has to revisit that line. The method that
     * waited is forgotten, so it never reaches the next sign-in.
     */
    private fun reportSignIn(
        method: LoginMethod?,
        newUser: Boolean,
    ) {
        val reported = method ?: methodAwaitingSecondFactor ?: LoginMethod.Google
        methodAwaitingSecondFactor = null
        analytics.track(if (newUser) AnalyticsEvent.SignUp(reported) else AnalyticsEvent.Login(reported))
    }
}

private fun NativeProvider.loginMethod(): LoginMethod =
    when (this) {
        NativeProvider.Google -> LoginMethod.Google
        NativeProvider.Apple -> LoginMethod.Apple
    }

/** Runs [block], turning every failure into [AuthResult.Failure]; cancellation passes through. */
private suspend fun <T> result(block: suspend () -> T): AuthResult<T> =
    try {
        AuthResult.Success(block())
    } catch (error: AuthException) {
        AuthResult.Failure(error.problem)
    } catch (error: CancellationException) {
        throw error
    }

/**
 * Runs the call that verifies a passkey. The backend answers a passkey it cannot verify with the same 401
 * `invalid_code` as a wrong code, which would say "That code didn't work" for something that is not a code. Other
 * failures keep their meaning: a back-off or lock, an expired sign-in, a lost connection.
 */
private suspend fun <T> asPasskeyProblem(verify: suspend () -> T): T =
    try {
        verify()
    } catch (error: AuthException) {
        if (error.problem == AuthProblem.InvalidCode) throw AuthException(AuthProblem.PasskeyRejected, error)
        throw error
    }

/** The method behind a name the backend uses (`methods` in its answer, `mfa_methods` in the browser redirect). */
internal fun secondFactorMethod(name: String): SecondFactorMethod? =
    when (name) {
        "otp" -> SecondFactorMethod.AuthenticatorApp
        "recovery" -> SecondFactorMethod.RecoveryCode
        "passkey" -> SecondFactorMethod.Passkey
        else -> null
    }

/** The platform's WebAuthn response as JSON; anything else means the ceremony failed on this device. */
private fun parseCredential(json: String): JsonObject =
    try {
        Json.parseToJsonElement(json).jsonObject
    } catch (
        @Suppress("SwallowedException") error: IllegalArgumentException,
    ) {
        throw AuthException(AuthProblem.PasskeyRejected)
    }

private fun String.digits(): String = filter { it in '0'..'9' }

private fun String.toInstantOrNull(): Instant? = runCatching { Instant.parse(this) }.getOrNull()

/** The first address among the account's sign-in methods, or null when none has one. */
fun Account.firstAddress(): String? = identities.firstNotNullOfOrNull { it.email?.takeIf(String::isNotBlank) }

/** How the account is named on screen: its [Account.name], else its first address; null when it has neither. */
fun Account.displayLabel(): String? = name?.takeIf(String::isNotBlank) ?: firstAddress()

private fun MeResponse.toAccount() =
    Account(
        id = id,
        name = profileName?.takeIf(String::isNotBlank) ?: handle?.takeIf(String::isNotBlank),
        identities = identities.map { it.toLinkedIdentity() },
        authenticatorApp = secondFactors.authenticatorApp,
        recoveryCodesLeft = secondFactors.recoveryCodesLeft,
        passkeys = secondFactors.passkeys,
        hasPassword = hasPassword,
    )

private fun IdentityResponse.toLinkedIdentity() =
    LinkedIdentity(
        id = id,
        provider =
            when (provider) {
                "google" -> IdentityProvider.Google
                "apple" -> IdentityProvider.Apple
                "email" -> IdentityProvider.Email
                else -> IdentityProvider.Other
            },
        email = email,
        privateEmail = privateEmail,
    )

private fun SessionResponse.toDeviceSession() =
    DeviceSession(
        id = id,
        deviceName = deviceName ?: userAgent?.let(::describeUserAgent),
        userAgent = userAgent,
        method = signInMethod,
        lastUsed = lastUsedAt.toInstantOrNull(),
        current = current,
    )

private fun PasskeyResponse.toPasskey() =
    Passkey(
        id = id,
        name = name,
        createdAt = createdAt.toInstantOrNull(),
        lastUsedAt = lastUsedAt?.toInstantOrNull(),
        synced = backedUp,
        securityKey = securityKey,
    )

/** "Chrome on macOS" from a browser's user agent: enough to recognize a device, without versions. */
internal fun describeUserAgent(userAgent: String): String? {
    val browser =
        when {
            "Edg/" in userAgent -> "Edge"
            "OPR/" in userAgent -> "Opera"
            "Firefox/" in userAgent || "FxiOS/" in userAgent -> "Firefox"
            "Chrome/" in userAgent || "CriOS/" in userAgent -> "Chrome"
            "Safari/" in userAgent -> "Safari"
            else -> null
        }
    val system =
        when {
            "iPhone" in userAgent || "iPad" in userAgent -> "iOS"
            "Android" in userAgent -> "Android"
            "Windows" in userAgent -> "Windows"
            "Mac OS X" in userAgent || "Macintosh" in userAgent -> "macOS"
            "CrOS" in userAgent -> "ChromeOS"
            "Linux" in userAgent -> "Linux"
            else -> null
        }
    return when {
        browser != null && system != null -> "$browser on $system"
        else -> browser ?: system
    }
}
