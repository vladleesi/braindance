// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.config.ApiConfig.AuthEndpoints
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.save
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException

/** Hands out access tokens; [SessionManager] in the app, a fake in tests. */
interface AccessTokenSource {
    suspend fun accessToken(): String?

    suspend fun refreshAfterRejection(rejected: String): String?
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

        on(Send) { request ->
            val path = request.url.encodedPathSegments.joinToString("/")
            if (AuthEndpoints.usesAuthCookies(path)) {
                with(credentials) { request.allowCookies() }
                request.csrfHeader()
            }
            attestation.token(limitedUse = AuthEndpoints.spendsAttestation(path))?.let {
                request.headers[ClientAttestation.HEADER] = it
            }
            val source = tokens().takeIf { AuthEndpoints.needsAccessToken(path) } ?: return@on proceed(request)
            val token = source.accessToken() ?: return@on proceed(request)
            request.headers[HttpHeaders.Authorization] = "Bearer $token"
            val call = proceed(request)
            if (call.response.status != HttpStatusCode.Unauthorized) return@on call
            val saved = call.save()
            if (!saved.isTokenRejection()) return@on saved
            val fresh = source.refreshAfterRejection(token) ?: return@on saved
            request.headers[HttpHeaders.Authorization] = "Bearer $fresh"
            proceed(request)
        }
    }

/**
 * A 401 for the token itself: expired, revoked, or missing. Other 401s, such as a step-up demand or a wrong code,
 * carry their own code and must reach the caller without a refresh.
 */
private suspend fun HttpClientCall.isTokenRejection(): Boolean {
    val code =
        try {
            backendJson.decodeFromString<ErrorEnvelope>(response.bodyAsText()).error.code
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception,
        ) {
            null
        }
    return code == null || code == TOKEN_REJECTED_CODE
}

private const val TOKEN_REJECTED_CODE = "unauthorized"
