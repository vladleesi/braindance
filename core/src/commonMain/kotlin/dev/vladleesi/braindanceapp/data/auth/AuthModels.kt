// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// Wire models for the backend's sign-in and account routes (backend README, "Sign-in"). Repositories map them to the
// domain types in AuthDomain.kt; UI state never holds them. Requests and answers that carry a token or a code are plain
// classes, like RefreshRequest, so none can reach a log or an error message through `toString`.

@Serializable
class TokenResponse(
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
class MfaRequiredResponse(
    @SerialName("mfa_required") val mfaRequired: Boolean,
    @SerialName("mfa_token") val mfaToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long,
    val methods: List<String>,
)

@Serializable
class NonceResponse(
    val nonce: String,
    @SerialName("expires_in") val expiresIn: Long,
)

@Serializable
class WebStartResponse(
    @SerialName("authorization_url") val authorizationUrl: String,
)

@Serializable
data class CodeSentResponse(
    val status: String,
    @SerialName("expires_in") val expiresIn: Long,
)

/**
 * The signed-in account. [profileName] and [handle] are the public profile's display name and username, null without a
 * profile. The app shows them and never [displayName], the name from sign-up or the provider. Not a data class, which
 * would generate comparison and copy code that nothing here uses, in every bundle that carries it.
 */
@Serializable
class MeResponse(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("profile_name") val profileName: String? = null,
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("created_at") val createdAt: String,
    val identities: List<IdentityResponse>,
    @SerialName("second_factors") val secondFactors: SecondFactorsResponse,
    @SerialName("has_password") val hasPassword: Boolean = false,
)

@Serializable
class IdentityResponse(
    val id: String,
    val provider: String,
    val email: String? = null,
    @SerialName("email_verified") val emailVerified: Boolean = false,
    @SerialName("private_email") val privateEmail: Boolean = false,
    @SerialName("linked_at") val linkedAt: String,
)

@Serializable
class SecondFactorsResponse(
    @SerialName("authenticator_app") val authenticatorApp: Boolean,
    @SerialName("recovery_codes_left") val recoveryCodesLeft: Int,
    val passkeys: Int,
)

@Serializable
class SessionResponse(
    val id: String,
    @SerialName("sign_in_method") val signInMethod: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_used_at") val lastUsedAt: String,
    @SerialName("user_agent") val userAgent: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
    val current: Boolean,
)

@Serializable
class PasskeyResponse(
    val id: String,
    val name: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_used_at") val lastUsedAt: String? = null,
    @SerialName("backed_up") val backedUp: Boolean = false,
    @SerialName("security_key") val securityKey: Boolean = false,
)

@Serializable
class TotpSetupResponse(
    val secret: String,
    @SerialName("otpauth_uri") val otpauthUri: String,
)

@Serializable
class RecoveryCodesResponse(
    @SerialName("recovery_codes") val recoveryCodes: List<String>,
)

/** A WebAuthn ceremony: [publicKey] is the options object for Credential Manager or `navigator.credentials`. */
@Serializable
class CeremonyResponse(
    @SerialName("request_id") val requestId: String,
    @SerialName("public_key") val publicKey: JsonElement,
)

@Serializable
data class DeletionResponse(
    @SerialName("erase_after") val eraseAfter: String,
)

@Serializable
internal class ErrorEnvelope(
    val error: ErrorBody,
)

@Serializable
internal class ErrorBody(
    val code: String,
)

@Serializable
internal class TokenRequest(
    @SerialName("id_token") val idToken: String,
    val nonce: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal class LinkRequest(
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
internal class WebStartRequest(
    @SerialName("return_to") val returnTo: String,
)

/**
 * The start of an email sign-up. [displayName] is never set: only versions before 0.41.0 sent a name here, and the
 * backend still accepts it. Since 0.41.0 the username is claimed after the code is accepted, with the profile's own
 * route, so nothing typed on the form reaches this request. The field stays so that the contract check finds the
 * backend's whole request. [signUpKey] is the flow's key, which this request, a resend, and the verify all carry.
 */
@Serializable
internal class SignUpRequest(
    val email: String,
    val password: String,
    @SerialName("display_name") val displayName: String? = null,
    /** The flow's [SignUpKey]. */
    @SerialName("sign_up_key") val signUpKey: String,
)

@Serializable
internal class EmailCodeRequest(
    val email: String,
    val code: String,
    @SerialName("device_name") val deviceName: String? = null,
    /** The key the sign-up started with, so only that start's code is read. */
    @SerialName("sign_up_key") val signUpKey: String,
)

@Serializable
internal class PasswordSignInRequest(
    val email: String,
    val password: String,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal class EmailRequest(
    val email: String,
)

@Serializable
internal class AddressCodeRequest(
    val email: String,
    val code: String,
)

@Serializable
internal class ResetRequest(
    val email: String,
    val code: String,
    val password: String,
)

@Serializable
internal class PasswordRequest(
    val password: String,
)

@Serializable
internal class SecondFactorRequest(
    @SerialName("mfa_token") val mfaToken: String? = null,
    val code: String? = null,
    @SerialName("recovery_code") val recoveryCode: String? = null,
    val passkey: PasskeyAnswer? = null,
)

@Serializable
internal class PasskeyAnswer(
    @SerialName("request_id") val requestId: String,
    val credential: JsonObject,
)

@Serializable
internal class MfaTokenRequest(
    @SerialName("mfa_token") val mfaToken: String? = null,
)

@Serializable
internal class PasskeySignInRequest(
    @SerialName("request_id") val requestId: String,
    val credential: JsonObject,
    @SerialName("device_name") val deviceName: String? = null,
)

@Serializable
internal class PasskeyRegistrationRequest(
    @SerialName("request_id") val requestId: String,
    val credential: JsonObject,
    val name: String? = null,
)

@Serializable
internal data class RenameRequest(
    val name: String,
)

@Serializable
internal class CodeRequest(
    val code: String,
)
