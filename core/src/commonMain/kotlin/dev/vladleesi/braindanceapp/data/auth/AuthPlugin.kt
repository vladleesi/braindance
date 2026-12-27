// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.config.ApiConfig.AuthEndpoints
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.save
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.util.AttributeKey

/**
 * Hands out access tokens. [SessionManager] is the source in the app, and a fake in tests.
 *
 * A request is bound to the session that was current when it began: it reads [sessionKey] first, before it waits for
 * anything, and asks for tokens with that key. A token is never handed to a key of an earlier session, whoever signed
 * in since. The calls without a key are bound to the session of the moment they are made.
 */
interface AccessTokenSource {
    /** The identity of the session now. Never suspends. A source with no sessions of its own has one for all. */
    fun sessionKey(): SessionKey = SessionKey.UNBOUND

    /**
     * A usable access token of the session of this moment, refreshed first when it is about to expire, or null when
     * nobody is signed in. Throws [AuthException] when a needed refresh cannot reach the backend. A request that may
     * wait before it sends uses the bound form instead, so that a sign-in meanwhile never lends it the new token.
     */
    suspend fun accessToken(): String?

    /**
     * As [accessToken], for the session [boundTo] names only: null when that session has ended or another has begun
     * since. The default, for a source with no sessions of its own, ignores the key.
     */
    suspend fun accessToken(boundTo: SessionKey): String? = accessToken()

    /**
     * Called when the backend refused [rejected] as expired or revoked: a new token, refreshed unless another caller
     * already replaced [rejected], or null when the session has ended.
     */
    suspend fun refreshAfterRejection(rejected: String): String?

    /** As [refreshAfterRejection], for the session [boundTo] names only: a session that changed since gets null. */
    suspend fun refreshAfterRejection(
        rejected: String,
        boundTo: SessionKey,
    ): String? = refreshAfterRejection(rejected)
}

/**
 * Proof that requests come from the genuine app: Firebase App Check on Android and iOS, nothing on the web (Turnstile
 * covers browsers). Returns null when the platform has no provider or the check failed; the backend then decides.
 */
fun interface ClientAttestation {
    /** [limitedUse] tokens work once, for routes the backend spends them on (sign-in and second factor). */
    suspend fun token(limitedUse: Boolean): String?

    companion object {
        val None = ClientAttestation { null }
        const val HEADER = "X-Firebase-AppCheck"
    }
}

/** Per-platform request details: browsers send cookies to the auth routes; apps need nothing. */
fun interface CredentialPolicy {
    fun HttpRequestBuilder.allowCookies()

    companion object {
        val None = CredentialPolicy { }
    }
}

class AuthPluginConfig {
    /** Resolved per request, so the client and the session manager can depend on each other. */
    var tokens: () -> AccessTokenSource? = { null }
    var attestation: ClientAttestation = ClientAttestation.None
    var credentials: CredentialPolicy = CredentialPolicy.None
}

/**
 * Attaches the access token to account routes and, when the backend refuses it as expired or revoked, refreshes once
 * and retries once. Other routes, such as game lists, never carry the token: Cloudflare does not cache requests with
 * `Authorization`, and the backend does not need it there.
 */
val AuthPlugin =
    createClientPlugin("BraindanceAuth", ::AuthPluginConfig) {
        val tokens = pluginConfig.tokens
        val attestation = pluginConfig.attestation
        val credentials = pluginConfig.credentials

        // Runs once per call, while Send below runs again for every retry. A retry copies the attributes, so all of its
        // attempts belong to the session the call began with, also when another account signs in between them.
        onRequest { request, _ ->
            if (AuthEndpoints.needsAccessToken(request.url.encodedPathSegments.joinToString("/"))) {
                tokens()?.let { request.attributes.put(CallSession, it.sessionKey()) }
            }
        }

        on(Send) { request ->
            val path = request.url.encodedPathSegments.joinToString("/")
            if (AuthEndpoints.usesAuthCookies(path)) {
                with(credentials) { request.allowCookies() }
                request.csrfHeader()
            }
            // The session this request belongs to was fixed when the call began, before attestation (which suspends on
            // the apps) or any other wait. It goes out with a token of that session or none, never one of a session
            // that began later.
            val source = tokens().takeIf { AuthEndpoints.needsAccessToken(path) }
            val key = request.attributes.getOrNull(CallSession)
            attestation.token(limitedUse = AuthEndpoints.spendsAttestation(path))?.let {
                request.headers[ClientAttestation.HEADER] = it
            }
            if (source == null || key == null) return@on proceed(request)
            val token = source.accessToken(key) ?: return@on proceed(request)
            request.headers[HttpHeaders.Authorization] = "Bearer $token"
            val call = proceed(request)
            if (call.response.status != HttpStatusCode.Unauthorized) return@on call
            val saved = call.save()
            if (!saved.isTokenRejection()) return@on saved
            val fresh = source.refreshAfterRejection(token, key) ?: return@on saved
            request.headers[HttpHeaders.Authorization] = "Bearer $fresh"
            proceed(request)
        }
    }

/**
 * A 401 for the token itself: expired, revoked, or missing. Other 401s, such as a step-up demand or a wrong code,
 * carry their own code and must reach the caller without a refresh.
 */
private suspend fun HttpClientCall.isTokenRejection(): Boolean {
    val code = response.errorCodeOrNull()
    return code == null || code == TOKEN_REJECTED_CODE
}

/** The session a call began with. */
private val CallSession = AttributeKey<SessionKey>("BraindanceCallSession")

private const val TOKEN_REJECTED_CODE = "unauthorized"
