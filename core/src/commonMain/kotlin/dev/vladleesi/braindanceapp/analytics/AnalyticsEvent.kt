// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/**
 * What a player did that visit counting may report. It never holds text a player typed or anything that names one:
 * the constructors take enums, so no other value compiles. Add an event as a class here, report it from the shared
 * code that knows the outcome, and add its row to `AnalyticsEventTest`.
 */
sealed class AnalyticsEvent(
    val name: String,
    val parameters: Map<String, String>,
) {
    /** A new account signed in, by [method]. */
    class SignUp(
        method: LoginMethod,
    ) : AnalyticsEvent("sign_up", mapOf("method" to method.value))

    /** An existing account signed in, by [method]. */
    class Login(
        method: LoginMethod,
    ) : AnalyticsEvent("login", mapOf("method" to method.value))

    /** The server confirmed that a game entered the library with [status]. */
    class LibraryAdd(
        status: LibraryStatus,
    ) : AnalyticsEvent("library_add", mapOf("status" to status.apiName))

    /** The server answered a search with [results] results. The words that were searched for are never sent. */
    class Search(
        results: ResultRange,
    ) : AnalyticsEvent("search", mapOf("results" to results.value))
}
