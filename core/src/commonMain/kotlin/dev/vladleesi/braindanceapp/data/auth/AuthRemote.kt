// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.config.ApiConfig.AuthEndpoints
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.retry
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** What a first-factor sign-in returned. */
sealed interface SignInResponse {
    data class Tokens(
        val tokens: TokenResponse,
    ) : SignInResponse

    /** [mfaToken] is null in browsers, where a cookie holds the pending sign-in. */
    data class SecondFactorNeeded(
        val mfaToken: String?,
        val methods: List<String>,
    ) : SignInResponse
}

/**
 * The backend's sign-in and account routes. Every call throws [AuthException] on failure. The HTTP client sends every
 * sign-in and session POST once, because nonces, codes, and refresh tokens work once. Only [SessionManager] sends a
 * refresh again, with its retry key, which the backend needs to accept it. [refreshTimeout] bounds each refresh
 * attempt.
 */
@Suppress("TooManyFunctions")
class AuthRemote(
    private val httpClient: HttpClient,
    private val refreshTimeout: Duration = REFRESH_TIMEOUT,
) {
    suspend fun nonce(): NonceResponse = call { httpClient.post(AuthEndpoints.NONCE) { once() }.body() }

    suspend fun nativeSignIn(
        provider: NativeProvider,
        idToken: String,
        nonce: String,
        displayName: String?,
        deviceName: String?,
    ): SignInResponse =
        call {
            signInResponse(
                httpClient.post(AuthEndpoints.token(provider.path)) {
                    jsonBody(TokenRequest(idToken, nonce, displayName, deviceName))
                },
            )
        }

    /** Browsers: where to send the page to sign in with [provider]; returns to [returnTo] on the web app. */
    suspend fun webStart(
        provider: NativeProvider,
        returnTo: String,
    ): WebStartResponse =
        call {
            httpClient.post(AuthEndpoints.webStart(provider.path)) { jsonBody(WebStartRequest(returnTo)) }.body()
        }

    /**
     * Sends one attempt of a refresh, numbered [retryAttempt] under [retryKey]. The request's own timeout ends it after
     * [refreshTimeout] and cancels it, which in browsers aborts the fetch, so a late answer can set no cookie. Returns
     * [RefreshOutcome.Retryable] when the answer was lost or the backend was briefly unavailable, and
     * [RefreshOutcome.Failed], with the backend's `Retry-After`, for any other failure. Only the caller's own
     * cancellation is thrown.
     */
    internal suspend fun refresh(
        refreshToken: String?,
        retryKey: String,
        retryAttempt: Int,
    ): RefreshOutcome =
        try {
            val response =
                httpClient.post(AuthEndpoints.REFRESH) {
                    timeout { requestTimeoutMillis = refreshTimeout.inWholeMilliseconds }
                    jsonBody(RefreshRequest(refreshToken, retryKey, retryAttempt))
                }
            RefreshOutcome.Rotated(response.body())
        } catch (error: ResponseException) {
            refreshFailure(error)
        } catch (
            // A timeout, a dropped connection, or an answer that could not be read. The browser engine reports a failed
            // fetch as a JsError, a Throwable that is not an Exception.
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            // The caller's own cancellation passes through. Ktor 3.6.2 hands a request timeout over as
            // HttpRequestTimeoutException on every platform, but one that still came as a cancellation carrying it is
            // no answer in time as well.
            if (error is CancellationException && !error.isNoAnswerInTime()) throw error
            RefreshOutcome.Retryable(AuthException(AuthProblem.Network, error), patient = error.isNoAnswerInTime())
        }

    private suspend fun refreshFailure(error: ResponseException): RefreshOutcome {
        val status = error.response.status.value
        // 401: expired, revoked, or reused. 400: not a token or retry the backend can read. Neither will ever work.
        if (status == UNAUTHORIZED || status == BAD_REQUEST) return RefreshOutcome.Refused
        val code = error.errorCode()
        val failure = error.toAuth(code)
        // Read here, since AuthProblem keeps it only for rate limits.
        val retryAfter = retryAfter(error.response.headers[HttpHeaders.RetryAfter])
        return when {
            // The backend said when to come back: sooner would be refused as well.
            retryAfter != null -> RefreshOutcome.Failed(failure, retryAfter)
            // A gateway that lost the backend's answer.
            status in RETRIED_STATUSES -> RefreshOutcome.Retryable(failure, patient = false)
            // A newer attempt of this refresh was answered first: the backend is up and the token already rotated.
            status == CONFLICT && code == REFRESH_SUPERSEDED -> RefreshOutcome.Retryable(failure, patient = true)
            else -> RefreshOutcome.Failed(failure, retryAfter = null)
        }
    }

    suspend fun logout(refreshToken: String?) {
        call { httpClient.post(AuthEndpoints.LOGOUT) { jsonBody(RefreshRequest(refreshToken)) } }
    }

    suspend fun logoutEverywhere() {
        call { httpClient.post(AuthEndpoints.LOGOUT_ALL) { once() } }
    }

    // Email and password

    suspend fun emailSignUp(
        email: String,
        password: String,
        displayName: String?,
    ): CodeSentResponse =
        call {
            httpClient
                .post(
                    AuthEndpoints.EMAIL_SIGN_UP,
                ) { jsonBody(SignUpRequest(email, password, displayName)) }
                .body()
        }

    suspend fun emailVerify(
        email: String,
        code: String,
        deviceName: String?,
    ): SignInResponse =
        call {
            signInResponse(
                httpClient.post(AuthEndpoints.EMAIL_VERIFY) { jsonBody(EmailCodeRequest(email, code, deviceName)) },
            )
        }

    suspend fun passwordSignIn(
        email: String,
        password: String,
        deviceName: String?,
    ): SignInResponse =
        call {
            signInResponse(
                httpClient.post(
                    AuthEndpoints.PASSWORD,
                ) { jsonBody(PasswordSignInRequest(email, password, deviceName)) },
            )
        }

    suspend fun passwordResetStart(email: String) {
        call { httpClient.post(AuthEndpoints.PASSWORD_RESET_START) { jsonBody(EmailRequest(email)) } }
    }

    suspend fun passwordReset(
        email: String,
        code: String,
        password: String,
    ) {
        call { httpClient.post(AuthEndpoints.PASSWORD_RESET) { jsonBody(ResetRequest(email, code, password)) } }
    }

    // Second factor at sign-in

    suspend fun mfaVerify(
        mfaToken: String?,
        code: String? = null,
        recoveryCode: String? = null,
        passkey: PasskeyAssertion? = null,
    ): TokenResponse =
        call {
            httpClient
                .post(AuthEndpoints.MFA_VERIFY) {
                    jsonBody(SecondFactorRequest(mfaToken, code, recoveryCode, passkey?.toAnswer()))
                }.body()
        }

    suspend fun mfaPasskeyOptions(mfaToken: String?): CeremonyResponse =
        call { httpClient.post(AuthEndpoints.MFA_PASSKEY_OPTIONS) { jsonBody(MfaTokenRequest(mfaToken)) }.body() }

    suspend fun passkeySignInOptions(): CeremonyResponse =
        call { httpClient.post(AuthEndpoints.PASSKEY_OPTIONS) { once() }.body() }

    suspend fun passkeySignIn(
        assertion: PasskeyAssertion,
        deviceName: String?,
    ): SignInResponse =
        call {
            signInResponse(
                httpClient.post(AuthEndpoints.PASSKEY_VERIFY) {
                    jsonBody(PasskeySignInRequest(assertion.requestId, assertion.credential, deviceName))
                },
            )
        }

    // Account (access token attached by AuthPlugin)

    suspend fun account(): MeResponse = call { httpClient.get(AuthEndpoints.ME).body() }

    suspend fun deleteAccount(): DeletionResponse = call { httpClient.delete(AuthEndpoints.ME) { once() }.body() }

    suspend fun sessions(): List<SessionResponse> = call { httpClient.get(AuthEndpoints.SESSIONS).body() }

    suspend fun revokeSession(id: String) {
        call { httpClient.delete(AuthEndpoints.session(id)) { once() } }
    }

    suspend fun link(
        provider: NativeProvider,
        idToken: String,
        nonce: String,
    ) {
        call { httpClient.post(AuthEndpoints.link(provider.path)) { jsonBody(LinkRequest(idToken, nonce)) } }
    }

    /** Browsers: where to send the page to connect [provider]. The page returns to [returnTo] on the web app. */
    suspend fun webLinkStart(
        provider: NativeProvider,
        returnTo: String,
    ): WebStartResponse =
        call {
            httpClient.post(AuthEndpoints.webLinkStart(provider.path)) { jsonBody(WebStartRequest(returnTo)) }.body()
        }

    suspend fun unlink(identityId: String) {
        call { httpClient.delete(AuthEndpoints.identity(identityId)) { once() } }
    }

    suspend fun stepUp(
        code: String? = null,
        recoveryCode: String? = null,
        passkey: PasskeyAssertion? = null,
    ) {
        call {
            httpClient.post(AuthEndpoints.STEP_UP) {
                jsonBody(SecondFactorRequest(code = code, recoveryCode = recoveryCode, passkey = passkey?.toAnswer()))
            }
        }
    }

    suspend fun stepUpPasskeyOptions(): CeremonyResponse =
        call { httpClient.post(AuthEndpoints.STEP_UP_PASSKEY_OPTIONS) { once() }.body() }

    suspend fun totpSetup(): TotpSetupResponse = call { httpClient.post(AuthEndpoints.TOTP) { once() }.body() }

    suspend fun totpConfirm(code: String): RecoveryCodesResponse =
        call { httpClient.post(AuthEndpoints.TOTP_CONFIRM) { jsonBody(CodeRequest(code)) }.body() }

    suspend fun totpDisable() {
        call { httpClient.delete(AuthEndpoints.TOTP) { once() } }
    }

    suspend fun newRecoveryCodes(): RecoveryCodesResponse =
        call { httpClient.post(AuthEndpoints.RECOVERY_CODES) { once() }.body() }

    suspend fun passkeys(): List<PasskeyResponse> = call { httpClient.get(AuthEndpoints.PASSKEYS).body() }

    suspend fun passkeyRegistrationOptions(): CeremonyResponse =
        call { httpClient.post(AuthEndpoints.PASSKEY_REGISTER_OPTIONS) { once() }.body() }

    suspend fun registerPasskey(
        requestId: String,
        credential: JsonObject,
        name: String?,
    ): PasskeyResponse =
        call {
            httpClient
                .post(AuthEndpoints.PASSKEY_REGISTER_VERIFY) {
                    jsonBody(PasskeyRegistrationRequest(requestId, credential, name))
                }.body()
        }

    suspend fun renamePasskey(
        id: String,
        name: String,
    ) {
        call { httpClient.patch(AuthEndpoints.passkey(id)) { jsonBody(RenameRequest(name)) } }
    }

    suspend fun deletePasskey(id: String) {
        call { httpClient.delete(AuthEndpoints.passkey(id)) { once() } }
    }

    suspend fun addEmailStart(email: String) {
        call { httpClient.post(AuthEndpoints.ME_EMAIL_START) { jsonBody(EmailRequest(email)) } }
    }

    suspend fun addEmailVerify(
        email: String,
        code: String,
    ) {
        call { httpClient.post(AuthEndpoints.ME_EMAIL_VERIFY) { jsonBody(AddressCodeRequest(email, code)) } }
    }

    suspend fun setPassword(password: String) {
        call { httpClient.post(AuthEndpoints.ME_PASSWORD) { jsonBody(PasswordRequest(password)) } }
    }

    suspend fun removePassword() {
        call { httpClient.delete(AuthEndpoints.ME_PASSWORD) { once() } }
    }

    private suspend fun signInResponse(response: HttpResponse): SignInResponse {
        val body = backendJson.parseToJsonElement(response.bodyAsText()).jsonObject
        return if (body.containsKey(MFA_REQUIRED_FIELD)) {
            val pending = backendJson.decodeFromJsonElement<MfaRequiredResponse>(body)
            SignInResponse.SecondFactorNeeded(pending.mfaToken, pending.methods)
        } else {
            SignInResponse.Tokens(backendJson.decodeFromJsonElement(body))
        }
    }

    companion object {
        /**
         * How long one refresh attempt may take, longer than other requests' five seconds: a cold backend can take
         * several seconds, and an attempt that gives up too soon is the lost answer the retry exists for.
         */
        val REFRESH_TIMEOUT = 10.seconds

        private const val MFA_REQUIRED_FIELD = "mfa_required"
        private const val UNAUTHORIZED = 401
        private const val BAD_REQUEST = 400
        private const val CONFLICT = 409
        private const val REFRESH_SUPERSEDED = "refresh_superseded"
        private val RETRIED_STATUSES = setOf(502, 503, 504)
    }
}

/** A passkey assertion for [requestId]'s ceremony, as the WebAuthn JSON the platform produced. */
data class PasskeyAssertion(
    val requestId: String,
    val credential: JsonObject,
)

private fun PasskeyAssertion.toAnswer() = PasskeyAnswer(requestId, credential)

/** Sign-in providers whose ID tokens the backend accepts. */
enum class NativeProvider(
    val path: String,
) {
    Google("google"),
    Apple("apple"),
}

/** Every auth request is sent once: retrying could spend a nonce, code, or refresh token twice. */
private fun HttpRequestBuilder.once() {
    retry { noRetry() }
}

private inline fun <reified T : Any> HttpRequestBuilder.jsonBody(body: T) {
    once()
    contentType(ContentType.Application.Json)
    setBody(body)
}

/** Runs an auth request and turns every failure into an [AuthException]; cancellation passes through. */
private suspend fun <T> call(block: suspend () -> T): T =
    try {
        block()
    } catch (error: AuthException) {
        throw error
    } catch (error: ResponseException) {
        throw error.toAuth()
    } catch (error: CancellationException) {
        throw error
    } catch (
        // The browser engine reports a failed fetch as a JsError, a Throwable that is not an Exception.
        @Suppress("TooGenericExceptionCaught") error: Throwable,
    ) {
        throw AuthException(AuthProblem.Network, error)
    }

private suspend fun ResponseException.toAuth(): AuthException = toAuth(errorCode())

private fun ResponseException.toAuth(code: String?): AuthException {
    val retryAfter = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
    return AuthException(AuthProblem.fromCode(response.status.value, code, retryAfter), this)
}

/** The backend's error `code`, or null when the body is not its error envelope. */
private suspend fun ResponseException.errorCode(): String? =
    try {
        backendJson.decodeFromString<ErrorEnvelope>(response.bodyAsText()).error.code
    } catch (error: CancellationException) {
        throw error
    } catch (
        @Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception,
    ) {
        null
    }

/**
 * A `Retry-After` value in whole seconds, or null for anything else, such as a date. Values too long to read count as
 * the longest pause, which [SessionManager] caps.
 */
internal fun retryAfter(value: String?): Duration? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() && it.all { char -> char in '0'..'9' } } ?: return null
    return (text.toLongOrNull() ?: Long.MAX_VALUE).coerceAtMost(MAX_RETRY_AFTER_SECONDS).seconds
}

// A day: far beyond the longest pause, and small enough to add to any instant.
private const val MAX_RETRY_AFTER_SECONDS = 86_400L

/**
 * Whether the attempt got no answer in time, at whatever stage it stalled. Ktor's own request timeout gives
 * [HttpRequestTimeoutException]. An engine's own timers can end the attempt first: OkHttp on Android reports its read
 * and connect timeouts as [SocketTimeoutException] and [ConnectTimeoutException], and Darwin on iOS reports
 * `NSURLErrorTimedOut` as [SocketTimeoutException]. The browser engine has no timer of its own.
 */
private fun Throwable.isNoAnswerInTime(): Boolean =
    generateSequence(this) { it.cause }.any {
        it is HttpRequestTimeoutException || it is SocketTimeoutException || it is ConnectTimeoutException
    }

/** Browsers send this with cookie requests; the backend refuses cookie use without it (CSRF). */
internal const val CSRF_HEADER = "X-Requested-With"
internal const val CSRF_HEADER_VALUE = "braindance"

internal fun HttpRequestBuilder.csrfHeader() = header(CSRF_HEADER, CSRF_HEADER_VALUE)
