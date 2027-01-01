// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.config

import dev.vladleesi.braindanceapp.data.profile.ProfileRules

object ApiConfig {
    object Endpoints {
        const val GAME_DETAILS = "v1/games/details"
        const val GAME_RECOMMENDATIONS = "v1/games/recommendations"
        const val MOST_ANTICIPATED = "v1/games/anticipated"
        const val TRENDING = "v1/games/trending"
        const val ALL_TIME = "v1/games/all-time"
        const val TOP_OF_YEAR = "v1/games/top-of-year"
        const val THIS_WEEK = "v1/games/this-week"
        const val GAME_SEARCH = "v1/games/search"
        const val EVENTS = "v1/events"
        const val EVENT_GAMES = "v1/events/games"
        const val GIVEAWAYS = "v1/giveaways"
        const val LATEST_VIDEO = "v1/videos/latest"
        const val POPULAR = "v1/games/popular"
    }

    /**
     * The signed-in player's library and lists (backend README, "Game tracker"). They need an access token, which
     * [AuthEndpoints.needsAccessToken] already covers for everything under `v1/me`.
     */
    object LibraryEndpoints {
        const val LIBRARY = "v1/me/library"
        const val OVERVIEW = "v1/me/library/overview"
        const val CHANGES = "v1/me/library/changes"
        const val SYNC = "v1/me/library/sync"
        const val IMPORTS = "v1/me/library/imports"
        const val IMPORT_GAMES = "v1/me/library/imports/games"
        const val IMPORT_MATCH = "v1/me/library/imports/match"
        const val IMPORT_UNDO = "v1/me/library/imports/undo"
        const val STANDINGS = "v1/me/library/standings"
        const val LISTS = "v1/me/lists"

        fun entry(gameId: Long) = "v1/me/library/${gameId.positive()}"

        fun game(gameId: Long) = "v1/me/games/${gameId.positive()}"

        fun list(listId: String) = "v1/me/lists/${listId.listId()}"

        fun listGames(listId: String) = "v1/me/lists/${listId.listId()}/games"

        fun listGame(
            listId: String,
            gameId: Long,
        ) = "v1/me/lists/${listId.listId()}/games/${gameId.positive()}"

        private fun Long.positive(): Long {
            require(this > 0) { INVALID_ID }
            return this
        }

        // A list ID is a UUID the client made; anything else would change the path.
        private fun String.listId(): String {
            require(isNotEmpty() && all { it in 'a'..'f' || it in '0'..'9' || it == '-' }) { INVALID_ID }
            return this
        }
    }

    /**
     * The player's own profile settings, and anyone's public profile. The own routes sit under `v1/me`, so
     * [AuthEndpoints.needsAccessToken] gives them the token. The public routes never carry the token or credentials,
     * which [AuthEndpoints.needsAccessToken] and [AuthEndpoints.usesAuthCookies] leave out by design: the backend reads
     * no identity there, and a token would only make the answer depend on who asks.
     */
    object ProfileEndpoints {
        const val MINE = "v1/me/profile"

        fun profile(handle: String) = "v1/profiles/${handle.handle()}"

        fun games(handle: String) = "${profile(handle)}/games"

        fun wishlist(handle: String) = "${profile(handle)}/wishlist"

        fun lists(handle: String) = "${profile(handle)}/lists"

        fun list(
            handle: String,
            listId: String,
        ) = "${lists(handle)}/${listId.listId()}"

        // A handle is 3 to 30 of A-Z, a-z, 0-9 and _. Anything else would change the path.
        private fun String.handle(): String {
            require(
                length in HANDLE_LENGTHS && all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' },
            ) {
                INVALID_ID
            }
            return this
        }

        // A list ID is a lowercase UUID, as the player's own lists use.
        private fun String.listId(): String {
            require(isNotEmpty() && all { it in 'a'..'f' || it in '0'..'9' || it == '-' }) { INVALID_ID }
            return this
        }

        private val HANDLE_LENGTHS = ProfileRules.MIN_HANDLE_LENGTH..ProfileRules.MAX_HANDLE_LENGTH
    }

    /** Sign-in and account routes (backend README, "Sign-in"). */
    object AuthEndpoints {
        const val NONCE = "v1/auth/nonce"
        const val REFRESH = "v1/auth/refresh"
        const val LOGOUT = "v1/auth/logout"
        const val LOGOUT_ALL = "v1/auth/logout-all"
        const val EMAIL_SIGN_UP = "v1/auth/email/sign-up"
        const val EMAIL_VERIFY = "v1/auth/email/verify"
        const val PASSWORD = "v1/auth/password"
        const val PASSWORD_RESET_START = "v1/auth/password/reset/start"
        const val PASSWORD_RESET = "v1/auth/password/reset"
        const val MFA_VERIFY = "v1/auth/mfa/verify"
        const val MFA_PASSKEY_OPTIONS = "v1/auth/mfa/passkey/options"
        const val PASSKEY_OPTIONS = "v1/auth/passkey/options"
        const val PASSKEY_VERIFY = "v1/auth/passkey/verify"
        const val ME = "v1/me"
        const val SESSIONS = "v1/me/sessions"
        const val STEP_UP = "v1/me/mfa/verify"
        const val STEP_UP_PASSKEY_OPTIONS = "v1/me/mfa/passkey/options"
        const val TOTP = "v1/me/mfa/totp"
        const val TOTP_CONFIRM = "v1/me/mfa/totp/confirm"
        const val RECOVERY_CODES = "v1/me/mfa/recovery-codes"
        const val PASSKEYS = "v1/me/passkeys"
        const val PASSKEY_REGISTER_OPTIONS = "v1/me/passkeys/register/options"
        const val PASSKEY_REGISTER_VERIFY = "v1/me/passkeys/register/verify"
        const val ME_EMAIL_START = "v1/me/email/start"
        const val ME_EMAIL_VERIFY = "v1/me/email/verify"
        const val ME_PASSWORD = "v1/me/password"

        fun token(provider: String) = "v1/auth/$provider/token"

        fun webStart(provider: String) = "v1/auth/$provider/start"

        fun link(provider: String) = "v1/me/identities/$provider/link"

        /** Browsers: where to send the page to connect [provider] to the signed-in account. Sets a binding cookie. */
        fun webLinkStart(provider: String) = "v1/me/identities/$provider/link/start"

        fun identity(id: String) = "v1/me/identities/${id.pathSegment()}"

        fun session(id: String) = "v1/me/sessions/${id.pathSegment()}"

        fun passkey(id: String) = "v1/me/passkeys/${id.pathSegment()}"

        /** Account routes: they need an access token, and browsers may send them credentials. */
        fun needsAccessToken(path: String): Boolean {
            val relative = path.trimStart('/')
            return relative == ME || relative.startsWith("$ME/") || relative == LOGOUT_ALL
        }

        /** Routes whose cookies (refresh, sign-in or link binding, pending second factor) browsers must send. */
        fun usesAuthCookies(path: String): Boolean {
            val relative = path.trimStart('/')
            return relative.startsWith("v1/auth/") || WebLinkStart.matches(relative)
        }

        private val WebLinkStart = Regex("""^v1/me/identities/[a-z]+/link/start$""")

        /**
         * Routes in the backend's default App Check replay groups, which spend each token, so they get a limited-use
         * one: `sign-in` (nonce, provider token, passkey sign-in) and `mfa`. Every other route accepts the cached
         * token, which keeps Play Integrity and App Attest calls to about one an hour.
         */
        fun spendsAttestation(path: String): Boolean {
            val relative = path.trimStart('/')
            return relative == NONCE ||
                ProviderToken.matches(relative) ||
                relative.startsWith("v1/auth/passkey/") ||
                relative.startsWith("v1/auth/mfa/")
        }

        private val ProviderToken = Regex("""^v1/auth/[a-z]+/token$""")

        // IDs come from the backend; anything but these characters would change the path.
        private fun String.pathSegment(): String {
            require(isNotEmpty() && all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }) {
                INVALID_ID
            }
            return this
        }
    }
}

private const val INVALID_ID = "Invalid ID"
