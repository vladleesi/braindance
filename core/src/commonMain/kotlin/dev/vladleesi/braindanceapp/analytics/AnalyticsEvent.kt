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
    ) : AnalyticsEvent("sign_up", mapOf(METHOD to method.value))

    /** An existing account signed in, by [method]. */
    class Login(
        method: LoginMethod,
    ) : AnalyticsEvent("login", mapOf(METHOD to method.value))

    /** The server confirmed that a game entered the library with [status]. */
    class LibraryAdd(
        status: LibraryStatus,
    ) : AnalyticsEvent("library_add", mapOf("status" to status.apiName))

    /**
     * An import added or moved [games] games, once for each import. [source] says where they came from, such as
     * `picks`, and never which games they were.
     */
    class LibraryImport(
        source: String,
        games: Int,
    ) : AnalyticsEvent("library_import", mapOf("import_source" to source, "games" to gameRange(games)))

    /** The server answered a search with [results] results. The words that were searched for are never sent. */
    class Search(
        results: ResultRange,
    ) : AnalyticsEvent("search", mapOf("results" to results.value))

    /**
     * A link was shared: the share sheet took it, it was copied, or a place of the share menu was pressed. It is
     * never reported for a cancelled sheet, a copy that failed, or a link that is not one of ours.
     */
    class Share(
        content: ShareContent,
        method: ShareMethod,
    ) : AnalyticsEvent("share", mapOf(CONTENT_TYPE to content.value, METHOD to method.value))

    /** A link that leaves Braindance was opened by a click, the Enter key, or the middle button. */
    class OpenLink(
        destination: LinkDestination,
    ) : AnalyticsEvent("open_link", mapOf("destination" to destination.value))

    /** The server confirmed that a new list was made, once for each list. */
    class ListCreate : AnalyticsEvent("list_create", emptyMap())

    /** The server confirmed that a [content] that was not public became public. */
    class MakePublic(
        content: PublicContent,
    ) : AnalyticsEvent("make_public", mapOf(CONTENT_TYPE to content.value))
}

private const val TENS_FROM = 10
private const val HUNDREDS_FROM = 100
private const val THOUSANDS_FROM = 1000

private fun gameRange(games: Int): String =
    when {
        games < TENS_FROM -> "1-9"
        games < HUNDREDS_FROM -> "10-99"
        games < THOUSANDS_FROM -> "100-999"
        else -> "1000+"
    }

// Parameter names that more than one event uses.
private const val METHOD = "method"
private const val CONTENT_TYPE = "content_type"
