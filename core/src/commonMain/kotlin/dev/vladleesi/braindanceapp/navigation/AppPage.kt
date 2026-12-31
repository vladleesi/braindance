// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.profile.ProfileRules
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.routes.UserSection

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

    /** Adding many games to the library at once. Only the Web app draws it. */
    data object LibraryImport : AppPage

    /** One of the player's own lists, by its ID: a lowercase UUID, as [LibraryRules.isListId] accepts. */
    data class LibraryList(
        val id: String,
    ) : AppPage

    /**
     * Settings, or one part of it. It replaces the earlier Profile and Account pages: `/profile` and `/account` still
     * open it, at [SettingsSection.Security] for the second, and the address is rewritten to the current one.
     */
    data class Settings(
        val section: SettingsSection? = null,
    ) : AppPage

    /**
     * Someone's public profile, or one part of it: `/u/{handle}`, `/u/{handle}/games`, `/wishlist`, `/lists`, and one
     * of their lists, `/u/{handle}/lists/{id}`, whose [listId] is a lowercase UUID or its first 8 characters
     * ([LibraryRules.isPublicListAddress]) and which only [UserSection.Lists] has. [handle] is as the link wrote it:
     * the profile is the same in any letter case, and the page decides what to show for a handle that has no profile.
     */
    data class User(
        val handle: String,
        val section: UserSection = UserSection.Overview,
        val listId: String? = null,
    ) : AppPage

    data object SignIn : AppPage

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

    /** Every place Braindance posts, the page a printed or filmed QR code opens. Only the Web app draws it. */
    data object Links : AppPage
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
private const val SETTINGS_PATH = "/settings"
private const val USER_PREFIX = "/u/"

// A profile address after /u/ has the handle and at most a part, or the handle, Lists, and a list ID.
private const val USER_PART_SEGMENTS = 2
private const val USER_LIST_SEGMENTS = 3

// Addresses of pages that no longer exist, still read so old links, bookmarks, installed apps, and a connect started
// before the change keep working. Each opens the page that replaced it, and the address is then rewritten.
// /profile and /account: deprecated since 0.40.0. Remove them no sooner than six months after 0.40.0 ships, once the
// edge logs show no requests to them, together with their web pages (webPages in webApp/build.gradle.kts), the dev
// server's list (webApp/vite.config.ts), the Android link path, and the connect return in BrowserAuthReturn.web.kt.
private val legacyPaths =
    mapOf(
        "/profile" to AppPage.Settings(),
        "/account" to AppPage.Settings(SettingsSection.Security),
    )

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
        AppPage.Settings() to SETTINGS_PATH,
        AppPage.SignIn to "/sign-in",
        AppPage.LibraryImport to "/library/import",
        AppPage.About to "/about",
        AppPage.Changelog() to CHANGELOG_PATH,
        AppPage.Roadmap to "/roadmap",
        AppPage.Links to "/links",
        AppPage.List(Compilation.Popular) to "/popular",
        AppPage.List(Compilation.Anticipated) to "/anticipated",
        AppPage.List(Compilation.Giveaways) to "/giveaways",
        AppPage.List(Compilation.AllTime) to "/all-time",
    ) +
        LibrarySection.entries.associate { section -> AppPage.Library(section) to section.path } +
        SettingsSection.entries.associate { section -> AppPage.Settings(section) to section.path }

/** The address of [this] page; equal pages always produce the same path. */
fun AppPage.toWebPath(): String =
    when (this) {
        is AppPage.Events -> id?.let { "$EVENTS_PREFIX$it" } ?: EVENTS_PATH
        is AppPage.Game -> "$GAME_PREFIX$id"
        is AppPage.Giveaway -> "$GIVEAWAY_PREFIX$id"
        is AppPage.LibraryList -> "$LIST_PREFIX$id"
        is AppPage.User -> "$USER_PREFIX$handle${section.suffix}${listId?.let { "/$it" }.orEmpty()}"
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
    legacyPaths[normalized]?.let { return it }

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
    userPage(normalized)?.let { return it }
    normalized
        .takeIf { it.startsWith(CHANGELOG_PREFIX) }
        ?.removePrefix(CHANGELOG_PREFIX)
        ?.takeIf(versionPattern::matches)
        ?.let { return AppPage.Changelog(it) }
    return null
}

/** The profile page `/u/{handle}`, one of its parts, or one of its lists, or null when the address is none of them. */
private fun userPage(path: String): AppPage.User? {
    if (!path.startsWith(USER_PREFIX)) return null
    val parts = path.removePrefix(USER_PREFIX).split('/')
    val handle = parts.first()
    // The same syntax the backend takes: anything else is not a profile, so no request is made for it.
    if (ProfileRules.cleanHandle(handle) != handle) return null
    val section =
        when (parts.size) {
            1 -> UserSection.Overview
            else -> UserSection.entries.firstOrNull { it != UserSection.Overview && it.suffix == "/${parts[1]}" }
        } ?: return null
    if (parts.size <= USER_PART_SEGMENTS) return AppPage.User(handle, section)
    // Shorter addresses returned just above, so there is a third part.
    val listId = parts[2]
    val isList = parts.size == USER_LIST_SEGMENTS && section == UserSection.Lists
    return AppPage.User(handle, section, listId).takeIf { isList && LibraryRules.isPublicListAddress(listId) }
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
