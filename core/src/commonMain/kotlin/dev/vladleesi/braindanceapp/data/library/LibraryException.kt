// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

/**
 * Why a library request failed, from the status and the backend's error `code`. Screens and repositories decide what to
 * do. The backend's messages never reach the UI.
 */
sealed interface LibraryProblem {
    /** The session ended or the token was refused: sign in again. */
    data object SessionEnded : LibraryProblem

    /** The backend could not be reached or did not answer in time. */
    data object Network : LibraryProblem

    /** No such game, list, or entry (`game_not_found`, `list_not_found`, or a missing entry). */
    data class NotFound(
        val code: String?,
    ) : LibraryProblem

    /** A limit or a state refused the change (`library_full`, `list_limit_reached`, `list_deleted`, ...). */
    data class Conflict(
        val code: String?,
    ) : LibraryProblem

    /** `If-Match` named another version. [currentEtag] is the current one when the backend sent it. */
    data class PreconditionFailed(
        val currentEtag: String?,
    ) : LibraryProblem

    /**
     * The server deleted a removal that this device's copy may not have received (`cursor_expired`): start again
     * without a cursor.
     */
    data object CursorExpired : LibraryProblem

    /**
     * The request was refused as invalid, by a client bug or a rule that changed: a 400, a 413 (too large), or a 415
     * (not JSON). [status] says which, and [code] is the backend's code such as `invalid_name`, or null when the answer
     * had none. What to do differs by both: a code about one change is not a code about the request.
     */
    data class Invalid(
        val status: Int,
        val code: String?,
    ) : LibraryProblem

    /** Too many requests. Try again after [retryAfterSeconds] when the backend said how long. */
    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : LibraryProblem

    /**
     * The backend or IGDB could not do it now, and nothing changed (`library_busy`, `games_unavailable`, a gateway
     * error). Try again after [retryAfterSeconds] when the backend said how long.
     */
    data class Unavailable(
        val code: String?,
        val retryAfterSeconds: Long?,
    ) : LibraryProblem

    /** Anything else, including an answer this client cannot read. */
    data class Unknown(
        val status: Int,
        val code: String?,
    ) : LibraryProblem

    companion object {
        /** The problem for an answer of [status] with error [code] and `Retry-After` [retryAfterSeconds]. */
        fun forAnswer(
            status: Int,
            code: String?,
            retryAfterSeconds: Long?,
            currentEtag: String? = null,
        ): LibraryProblem =
            when (status) {
                HTTP_UNAUTHORIZED -> SessionEnded
                HTTP_NOT_FOUND -> NotFound(code)
                HTTP_CONFLICT -> Conflict(code)
                HTTP_PRECONDITION_FAILED -> PreconditionFailed(currentEtag)
                HTTP_GONE -> if (code == CURSOR_EXPIRED) CursorExpired else Unknown(status, code)
                HTTP_TOO_MANY_REQUESTS -> RateLimited(retryAfterSeconds)
                HTTP_BAD_REQUEST, HTTP_PAYLOAD_TOO_LARGE, HTTP_UNSUPPORTED_MEDIA_TYPE -> Invalid(status, code)
                HTTP_BAD_GATEWAY, HTTP_SERVICE_UNAVAILABLE, HTTP_GATEWAY_TIMEOUT -> Unavailable(code, retryAfterSeconds)
                else -> Unknown(status, code)
            }

        const val CURSOR_EXPIRED = "cursor_expired"
        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_CONFLICT = 409
        private const val HTTP_GONE = 410
        private const val HTTP_PRECONDITION_FAILED = 412
        private const val HTTP_PAYLOAD_TOO_LARGE = 413
        private const val HTTP_UNSUPPORTED_MEDIA_TYPE = 415
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_BAD_GATEWAY = 502
        private const val HTTP_SERVICE_UNAVAILABLE = 503
        private const val HTTP_GATEWAY_TIMEOUT = 504
    }
}

/** A failed library request. */
class LibraryException(
    val problem: LibraryProblem,
    cause: Throwable? = null,
) : Exception("Library request failed: $problem", cause)
