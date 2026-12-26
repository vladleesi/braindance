// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// Wire models for the backend's sign-in and account routes (backend README, "Sign-in"). Repositories map them to the
// domain types in AuthDomain.kt; UI state never holds them.

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Long,
    /** Apps only: browsers get the refresh token as an HttpOnly cookie. */
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("session_id") val sessionId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("new_user") val newUser: Boolean? = null,
)

/** A sign-in that needs a second factor answers this instead of tokens. */
@Serializable
data class MfaRequiredResponse(
    @SerialName("mfa_required") val mfaRequired: Boolean,
    @SerialName("mfa_token") val mfaToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long,
    val methods: List<String>,
)

@Serializable
data class NonceResponse(
    val nonce: String,
    @SerialName("expires_in") val expiresIn: Long,
)

@Serializable
data class WebStartResponse(
    @SerialName("authorization_url") val authorizationUrl: String,
)

@Serializable
data class CodeSentResponse(
    val status: String,
    @SerialName("expires_in") val expiresIn: Long,
)

@Serializable
data class MeResponse(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("created_at") val createdAt: String,
    val identities: List<IdentityResponse>,
    @SerialName("second_factors") val secondFactors: SecondFactorsResponse,
    @SerialName("has_password") val hasPassword: Boolean = false,
)

@Serializable
data class IdentityResponse(
    val id: String,
    val provider: String,
    val email: String? = null,
    @SerialName("email_verified") val emailVerified: Boolean = false,
    @SerialName("private_email") val privateEmail: Boolean = false,
    @SerialName("linked_at") val linkedAt: String,
)

@Serializable
data class SecondFactorsResponse(
    @SerialName("authenticator_app") val authenticatorApp: Boolean,
    @SerialName("recovery_codes_left") val recoveryCodesLeft: Int,
    val passkeys: Int,
)

@Serializable
data class SessionResponse(
    val id: String,
    @SerialName("sign_in_method") val signInMethod: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_used_at") val lastUsedAt: String,
    @SerialName("user_agent") val userAgent: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
    val current: Boolean,
)

@Serializable
data class PasskeyResponse(
    val id: String,
    val name: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_used_at") val lastUsedAt: String? = null,
    @SerialName("backed_up") val backedUp: Boolean = false,
    @SerialName("security_key") val securityKey: Boolean = false,
)

@Serializable
data class TotpSetupResponse(
    val secret: String,
    @SerialName("otpauth_uri") val otpauthUri: String,
)

@Serializable
data class RecoveryCodesResponse(
    @SerialName("recovery_codes") val recoveryCodes: List<String>,
)

/** A WebAuthn ceremony: [publicKey] is the options object for Credential Manager or `navigator.credentials`. */
@Serializable
data class CeremonyResponse(
    @SerialName("request_id") val requestId: String,
    @SerialName("public_key") val publicKey: JsonElement,
)

@Serializable
data class DeletionResponse(
    @SerialName("erase_after") val eraseAfter: String,
)

@Serializable
internal data class ErrorEnvelope(
    val error: ErrorBody,
)

@Serializable
internal data class ErrorBody(
    val code: String,
)

@Serializable
internal data class TokenRequest(
    @SerialName("id_token") val idToken: String,
    val nonce: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal data class LinkRequest(
    @SerialName("id_token") val idToken: String,
    val nonce: String,
)

/**
 * The body of a refresh or a sign-out. [retryKey] and [retryAttempt] go only with a refresh, both or neither (see
 * [RefreshRetry]). Not a data class, so no token or key can reach a log or an error message through `toString`.
 */
@Serializable
internal class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("retry_key") val retryKey: String? = null,
    @SerialName("retry_attempt") val retryAttempt: Int? = null,
)

@Serializable
internal data class WebStartRequest(
    @SerialName("return_to") val returnTo: String,
)

@Serializable
internal data class SignUpRequest(
    val email: String,
    val password: String,
    @SerialName("display_name") val displayName: String? = null,
)

@Serializable
internal data class EmailCodeRequest(
    val email: String,
    val code: String,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal data class PasswordSignInRequest(
    val email: String,
    val password: String,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal data class EmailRequest(
    val email: String,
)

@Serializable
internal data class AddressCodeRequest(
    val email: String,
    val code: String,
)

@Serializable
internal data class ResetRequest(
    val email: String,
    val code: String,
    val password: String,
)

@Serializable
internal data class PasswordRequest(
    val password: String,
)

@Serializable
internal data class SecondFactorRequest(
    @SerialName("mfa_token") val mfaToken: String? = null,
    val code: String? = null,
    @SerialName("recovery_code") val recoveryCode: String? = null,
    val passkey: PasskeyAnswer? = null,
)

@Serializable
internal data class PasskeyAnswer(
    @SerialName("request_id") val requestId: String,
    val credential: JsonObject,
)

@Serializable
internal data class MfaTokenRequest(
    @SerialName("mfa_token") val mfaToken: String? = null,
)

@Serializable
internal data class PasskeySignInRequest(
    @SerialName("request_id") val requestId: String,
    val credential: JsonObject,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal data class PasskeyRegistrationRequest(
    @SerialName("request_id") val requestId: String,
    val credential: JsonObject,
    val name: String? = null,
)

@Serializable
internal data class RenameRequest(
    val name: String,
)

@Serializable
internal data class CodeRequest(
    val code: String,
)
