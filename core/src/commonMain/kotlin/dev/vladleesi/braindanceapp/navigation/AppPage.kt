// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection

/**
 * A page of the app as its address names it, without any UI: the table that browser addresses, app links, and shared
 * links are read from and written to. The shared module maps its navigation routes to these pages.
 */
sealed interface AppPage {
    data object Home : AppPage

    data object Discover : AppPage

    data object Releases : AppPage

    data object News : AppPage

    /** The library, or one part of it. Mobile apps show every part in their Library tab. */
    data class Library(
        val section: LibrarySection = LibrarySection.All,
    ) : AppPage

    /** One of the player's own lists, by its ID: a lowercase UUID, as [LibraryRules.isListId] accepts. */
    data class LibraryList(
        val id: String,
    ) : AppPage

    data object Profile : AppPage

    data object SignIn : AppPage

    data object Account : AppPage

    /** The whole list of a Home section. */
    data class List(
        val compilation: Compilation,
    ) : AppPage

    /** The events list, or the event with [id]. */
    data class Events(
        val id: Int? = null,
    ) : AppPage

    data class Game(
        val id: Int,
    ) : AppPage

    data class Giveaway(
        val id: Int,
    ) : AppPage

    /** What Braindance is, who makes it, and its questions and answers. Only the Web app draws it. */
    data object About : AppPage

    /**
     * The release notes: the latest release, or the release with [version], such as "0.39.0". The address only checks
     * the version's shape. Whether that release exists is for the page to say. Only the Web app draws it.
     */
    data class Changelog(
        val version: String? = null,
    ) : AppPage

    /** What is done and what comes next. Only the Web app draws it. */
    data object Roadmap : AppPage
}

private const val GAME_PREFIX = "/games/"

// Game links published before the `/games/` address; still opened, then rewritten to the current address.
private const val LEGACY_GAME_PREFIX = "/game/"
private const val GIVEAWAY_PREFIX = "/giveaway/"
private const val EVENTS_PATH = "/events"
private const val EVENTS_PREFIX = "$EVENTS_PATH/"
private const val LIST_PREFIX = "/lists/"
private const val CHANGELOG_PATH = "/changelog"
private const val CHANGELOG_PREFIX = "$CHANGELOG_PATH/"

// Links longer than this are not app addresses; the bound keeps parsing cheap for arbitrary input.
private const val MAX_APP_LINK_LENGTH = 2048

// Each fixed path also needs a page in webPages (webApp/build.gradle.kts), and the ID paths a route in the Web app's
// _routes.json, _redirects and _worker.js, so Cloudflare Pages answers them with the app instead of a 404. A release's
// address is a fixed page too: webPages has one for each release in CHANGELOG.md.
private val fixedPaths =
    mapOf<AppPage, String>(
        AppPage.Events() to EVENTS_PATH,
        AppPage.Home to "/",
        AppPage.Discover to "/discover",
        AppPage.Releases to "/releases",
        AppPage.News to "/news",
        AppPage.Profile to "/profile",
        AppPage.SignIn to "/sign-in",
        AppPage.Account to "/account",
        AppPage.About to "/about",
        AppPage.Changelog() to CHANGELOG_PATH,
        AppPage.Roadmap to "/roadmap",
        AppPage.List(Compilation.Popular) to "/popular",
        AppPage.List(Compilation.Anticipated) to "/anticipated",
        AppPage.List(Compilation.Giveaways) to "/giveaways",
        AppPage.List(Compilation.AllTime) to "/all-time",
    ) + LibrarySection.entries.associate { section -> AppPage.Library(section) to section.path }

/** The address of [this] page; equal pages always produce the same path. */
fun AppPage.toWebPath(): String =
    when (this) {
        is AppPage.Events -> id?.let { "$EVENTS_PREFIX$it" } ?: EVENTS_PATH
        is AppPage.Game -> "$GAME_PREFIX$id"
        is AppPage.Giveaway -> "$GIVEAWAY_PREFIX$id"
        is AppPage.LibraryList -> "$LIST_PREFIX$id"
        is AppPage.Changelog -> version?.let { "$CHANGELOG_PREFIX$it" } ?: CHANGELOG_PATH
        else -> fixedPaths[this] ?: "/"
    }

// An ID in an address is written like the edge worker's routes read it: 1 to 10 ASCII digits without a leading zero.
private val idPattern = Regex("[1-9][0-9]{0,9}")

// A release's version as CHANGELOG.md names it: three numbers without leading zeros.
private val versionPattern = Regex("(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,3})")

/** The page at [path], or null for an address this app does not serve, such as an invalid or non-positive ID. */
fun webPathToPage(path: String?): AppPage? {
    val normalized = path?.takeIf { it.isNotEmpty() } ?: return AppPage.Home
    fixedPaths.entries.firstOrNull { it.value == normalized }?.let { return it.key }

    // Anything else, such as a leading zero or a digit from another script, would open a page the web app answers
    // with its 404.
    fun id(prefix: String) =
        normalized
            .removePrefix(prefix)
            .takeIf { normalized.startsWith(prefix) && idPattern.matches(it) }
            ?.toIntOrNull()
    (id(GAME_PREFIX) ?: id(LEGACY_GAME_PREFIX))?.let { return AppPage.Game(it) }
    id(EVENTS_PREFIX)?.let { return AppPage.Events(it) }
    id(GIVEAWAY_PREFIX)?.let { return AppPage.Giveaway(it) }
    // Only a canonical lowercase UUID names a list. The same rule decides what the backend accepts.
    normalized
        .takeIf { it.startsWith(LIST_PREFIX) }
        ?.removePrefix(LIST_PREFIX)
        ?.takeIf(LibraryRules::isListId)
        ?.let { return AppPage.LibraryList(it) }
    normalized
        .takeIf { it.startsWith(CHANGELOG_PREFIX) }
        ?.removePrefix(CHANGELOG_PREFIX)
        ?.takeIf(versionPattern::matches)
        ?.let { return AppPage.Changelog(it) }
    return null
}

/**
 * The page a link to this environment's Web app ([webOrigin], from AppEndpoints) opens, or null for anything else.
 * Only `https` links to that origin itself count, so the staging app ignores production links and the store app
 * ignores staging links: no other scheme, host, port, or user information. The path is read like a browser address
 * ([webPathToPage]), so a link opens the same page in every app; a query or fragment is ignored. The link is only
 * ever turned into a page, never opened or followed.
 */
fun appLinkPage(
    url: String?,
    webOrigin: String,
): AppPage? {
    if (url == null || url.length > MAX_APP_LINK_LENGTH || !webOrigin.startsWith("https://")) return null
    // Scheme and host are case-insensitive; the path is not.
    if (!url.startsWith(webOrigin, ignoreCase = true)) return null
    val rest = url.substring(webOrigin.length)
    // Anything but the end, a path, a query, or a fragment would make the origin's host part of a longer host name or
    // add a port.
    if (rest.isNotEmpty() && rest.first() !in "/?#") return null
    val path = rest.substringBefore('?').substringBefore('#')
    return webPathToPage(path)
}

/**
 * The canonical link to [this] page: the Web app's `https` origin and the page's address, never an API endpoint or a
 * third-party URL. Null when the link would not open the same page again, such as for an ID no page accepts, so a
 * broken link is never shared.
 */
fun AppPage.shareUrl(webOrigin: String): String? {
    val url = webOrigin + toWebPath()
    return url.takeIf { appLinkPage(it, webOrigin) == this }
}
