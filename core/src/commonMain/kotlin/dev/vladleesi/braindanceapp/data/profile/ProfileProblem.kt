// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlin.time.Duration

/**
 * Why a profile request failed, from the status and the backend's error `code`. Screens decide what to say. The
 * backend's messages never reach the UI.
 */
sealed interface ProfileProblem {
    /** The session ended or the token was refused: sign in again. Only the player's own profile can say it. */
    data object SessionEnded : ProfileProblem

    /** The backend could not be reached or did not answer in time. */
    data object Network : ProfileProblem

    /**
     * A public page that is not available. It is one answer for every reason, so that a private profile cannot be told
     * from one that does not exist: no such handle, a profile or a part of it that is off, a private list, a bad ID.
     */
    data object NotAvailable : ProfileProblem

    /** The first change needs a username (`handle_required`). */
    data object HandleRequired : ProfileProblem

    /** Another account has the username, or released it in the last 30 days (`handle_taken`). */
    data object HandleTaken : ProfileProblem

    /** Moderation hid the profile, so it cannot be turned on (`profile_hidden`). */
    data object ProfileHidden : ProfileProblem

    /** A value was refused. [code] says which, such as `invalid_bio`, or is null when the answer had none. */
    data class Invalid(
        val code: String?,
    ) : ProfileProblem

    /** Too many requests. Try again after [retryAfter] when the backend said how long. */
    data class RateLimited(
        val retryAfter: Duration?,
    ) : ProfileProblem

    /** The backend could not do it now (`library_busy` or a gateway error), and nothing changed. */
    data class Unavailable(
        val retryAfter: Duration?,
    ) : ProfileProblem

    /** Anything else, including an answer this client cannot read. */
    data class Unknown(
        val status: Int,
        val code: String?,
    ) : ProfileProblem

    companion object {
        /** The problem for an answer of [status] with error [code] and `Retry-After` [retryAfter]. */
        fun forAnswer(
            status: Int,
            code: String?,
            retryAfter: Duration?,
        ): ProfileProblem =
            when (status) {
                HTTP_BAD_REQUEST -> if (code == HANDLE_REQUIRED) HandleRequired else Invalid(code)
                HTTP_UNAUTHORIZED -> SessionEnded
                HTTP_FORBIDDEN -> if (code == PROFILE_HIDDEN) ProfileHidden else Unknown(status, code)
                HTTP_NOT_FOUND -> NotAvailable
                HTTP_CONFLICT -> if (code == HANDLE_TAKEN) HandleTaken else Unknown(status, code)
                HTTP_TOO_MANY_REQUESTS -> RateLimited(retryAfter)
                HTTP_BAD_GATEWAY, HTTP_SERVICE_UNAVAILABLE, HTTP_GATEWAY_TIMEOUT -> Unavailable(retryAfter)
                else -> Unknown(status, code)
            }

        private const val HANDLE_REQUIRED = "handle_required"
        private const val HANDLE_TAKEN = "handle_taken"
        private const val PROFILE_HIDDEN = "profile_hidden"
        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_CONFLICT = 409
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_BAD_GATEWAY = 502
        private const val HTTP_SERVICE_UNAVAILABLE = 503
        private const val HTTP_GATEWAY_TIMEOUT = 504
    }
}
