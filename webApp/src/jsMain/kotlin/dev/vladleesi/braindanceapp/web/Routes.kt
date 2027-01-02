// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.navigation.webPathToPage
import kotlin.js.JsExport
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection as CoreLibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection as CoreSettingsSection

/** A full list behind a Home section. */
@JsExport
enum class ListKind {
    Popular,
    Anticipated,
    Giveaways,
    AllTime,
}

/** A part of the library that has an address, in the order the side column lists them. */
@JsExport
enum class LibrarySection {
    /** Every game in the collection. */
    All,
    Playing,
    Completed,
    Backlog,
    Paused,
    Dropped,
    Wishlist,

    /** The overview of the player's own lists. */
    Lists,
}

/** Which page an address opens: one entry per page the web app draws. */
@JsExport
enum class PageKind {
    Home,
    Discover,
    Popular,
    Anticipated,
    Giveaways,
    AllTime,
    Game,
    Giveaway,
    Events,
    Event,
    Releases,
    News,
    Library,

    /** One of the player's own lists, named by [PageRef.listId]. */
    LibraryList,

    /** Someone's public profile: [PageRef.handle], its part [PageRef.userPart], and for one list [PageRef.listId]. */
    User,

    /** Settings, or the part [PageRef.settings] names. It replaces the earlier Profile and Account pages. */
    Settings,
    SignIn,
    About,

    /** The release notes: the latest release, or the one named by [PageRef.version]. */
    Changelog,
    Roadmap,

    /** Every place Braindance posts: the page a printed or filmed QR code opens. */
    Links,

    /** Adding many games to the library at once. */
    LibraryImport,
}

/**
 * A page with its [id] for the pages of one game, giveaway, or event, its [section] for a library page, its [listId]
 * for one list, its [version] for one release in the changelog, and its [settings] for a part of Settings (Profile,
 * Security, or Appearance, as the names of Settings' parts), or null for Settings itself. A profile page has its
 * [handle] and [userPart]. Each other value is null.
 */
@JsExport
class PageRef internal constructor(
    val kind: PageKind,
    val id: Int?,
    val section: LibrarySection? = null,
    val listId: String? = null,
    val version: String? = null,
    val settings: String? = null,
    val handle: String? = null,
    val userPart: UserPart? = null,
)

/**
 * The app's addresses, read and written by the same table the Android and iOS apps use for links. Paths here are app
 * paths: they start with `/` and do not include the site's base path, which the web app adds and removes.
 */
@JsExport
class Routes internal constructor() {
    /**
     * The page at [appPath], or null for an address the app does not serve, such as an unknown path or an ID that is
     * not a positive number. A trailing slash is ignored, and a legacy game address opens its game: compare
     * [canonicalPath] with the address to replace it.
     */
    fun resolve(appPath: String): PageRef? {
        if (appPath.isEmpty() || appPath.length > MAX_APP_PATH_LENGTH || !appPath.startsWith('/')) return null
        // One trailing slash after a page's path; "//" is not Home.
        val path = if (appPath.length > 1) appPath.removeSuffix("/") else appPath
        if (path == "/" && appPath != "/") return null
        return webPathToPage(path)?.toRef()
    }

    /** The address of [page]; equal pages always give the same path. */
    fun canonicalPath(page: PageRef): String = page.toAppPage()?.toWebPath() ?: home()

    fun home(): String = AppPage.Home.toWebPath()

    fun discover(): String = AppPage.Discover.toWebPath()

    fun list(kind: ListKind): String = AppPage.List(kind.compilation()).toWebPath()

    fun game(id: Int): String = AppPage.Game(id).toWebPath()

    fun giveaway(id: Int): String = AppPage.Giveaway(id).toWebPath()

    fun events(): String = AppPage.Events().toWebPath()

    fun event(id: Int): String = AppPage.Events(id).toWebPath()

    /** Settings. A phone shows its list of parts, a computer its first part. */
    fun settings(): String = AppPage.Settings().toWebPath()

    /** The address of the part of Settings that [part] names, or of Settings itself when it names none. */
    fun settingsPart(part: String): String = AppPage.Settings(part.toSettingsSection()).toWebPath()

    fun signIn(): String = AppPage.SignIn.toWebPath()

    /** The profile of [handle], or Home when [handle] is not a username. */
    fun user(handle: String): String = userPart(handle, UserPart.Overview)

    /** One part of [handle]'s profile, or Home when [handle] is not a username. */
    fun userPart(
        handle: String,
        part: UserPart,
    ): String = userPage(AppPage.User(handle, part.toCore()))

    /** The list [listId] of [handle]'s profile, or Home when either is not valid. */
    fun userList(
        handle: String,
        listId: String,
    ): String = userPage(AppPage.User(handle, UserSection.Lists, listId))

    // A page the table would not read back is no address: Home stands in, as for a bad list ID.
    private fun userPage(page: AppPage.User): String = page.toWebPath().takeIf { webPathToPage(it) == page } ?: home()

    fun releases(): String = AppPage.Releases.toWebPath()

    fun news(): String = AppPage.News.toWebPath()

    fun library(): String = AppPage.Library().toWebPath()

    /** The address of one part of the library. */
    fun librarySection(section: LibrarySection): String = AppPage.Library(section.toCore()).toWebPath()

    fun about(): String = AppPage.About.toWebPath()

    /**
     * The notes of the release [version], such as "0.39.0", or the latest release's notes when [version] is null or
     * not a version.
     */
    fun changelog(version: String?): String = (version?.toRelease() ?: AppPage.Changelog()).toWebPath()

    fun roadmap(): String = AppPage.Roadmap.toWebPath()

    fun links(): String = AppPage.Links.toWebPath()

    fun libraryImport(): String = AppPage.LibraryImport.toWebPath()

    /** The address of the list [id], or the library when [id] is not a list ID. */
    fun libraryList(id: String): String =
        (id.takeIf(LibraryRules::isListId)?.let(AppPage::LibraryList) ?: AppPage.Library()).toWebPath()

    private companion object {
        // The same bound the page table applies to links.
        const val MAX_APP_PATH_LENGTH = 2048
    }
}

internal fun ListKind.compilation(): Compilation =
    when (this) {
        ListKind.Popular -> Compilation.Popular
        ListKind.Anticipated -> Compilation.Anticipated
        ListKind.Giveaways -> Compilation.Giveaways
        ListKind.AllTime -> Compilation.AllTime
    }

internal fun AppPage.toRef(): PageRef =
    when (this) {
        AppPage.Home -> PageRef(PageKind.Home, null)
        AppPage.Discover -> PageRef(PageKind.Discover, null)
        AppPage.Releases -> PageRef(PageKind.Releases, null)
        AppPage.News -> PageRef(PageKind.News, null)
        is AppPage.Library -> PageRef(PageKind.Library, null, section = section.toFacade())
        is AppPage.LibraryList -> PageRef(PageKind.LibraryList, null, listId = id)
        AppPage.LibraryImport -> PageRef(PageKind.LibraryImport, null)
        is AppPage.User ->
            PageRef(PageKind.User, null, listId = listId, handle = handle, userPart = section.toFacade())
        is AppPage.Settings -> PageRef(PageKind.Settings, null, settings = section?.name)
        AppPage.SignIn -> PageRef(PageKind.SignIn, null)
        AppPage.About -> PageRef(PageKind.About, null)
        is AppPage.Changelog -> PageRef(PageKind.Changelog, null, version = version)
        AppPage.Roadmap -> PageRef(PageKind.Roadmap, null)
        AppPage.Links -> PageRef(PageKind.Links, null)
        is AppPage.List ->
            when (compilation) {
                Compilation.Popular -> PageRef(PageKind.Popular, null)
                Compilation.Anticipated -> PageRef(PageKind.Anticipated, null)
                Compilation.Giveaways -> PageRef(PageKind.Giveaways, null)
                Compilation.AllTime -> PageRef(PageKind.AllTime, null)
            }
        is AppPage.Events -> PageRef(if (id == null) PageKind.Events else PageKind.Event, id)
        is AppPage.Game -> PageRef(PageKind.Game, id)
        is AppPage.Giveaway -> PageRef(PageKind.Giveaway, id)
    }

/** The page [this] names, or null when a page with an ID has none or one that is not positive. */
internal fun PageRef.toAppPage(): AppPage? {
    val positiveId = id?.takeIf { it > 0 }
    return when (kind) {
        PageKind.Home -> AppPage.Home
        PageKind.Discover -> AppPage.Discover
        PageKind.Popular -> AppPage.List(Compilation.Popular)
        PageKind.Anticipated -> AppPage.List(Compilation.Anticipated)
        PageKind.Giveaways -> AppPage.List(Compilation.Giveaways)
        PageKind.AllTime -> AppPage.List(Compilation.AllTime)
        PageKind.Game -> positiveId?.let(AppPage::Game)
        PageKind.Giveaway -> positiveId?.let(AppPage::Giveaway)
        PageKind.Events -> AppPage.Events()
        PageKind.Event -> positiveId?.let { AppPage.Events(it) }
        PageKind.Releases -> AppPage.Releases
        PageKind.News -> AppPage.News
        PageKind.Library -> AppPage.Library(section?.toCore() ?: CoreLibrarySection.All)
        PageKind.LibraryList -> listId?.takeIf(LibraryRules::isListId)?.let(AppPage::LibraryList)
        PageKind.LibraryImport -> AppPage.LibraryImport
        PageKind.User ->
            handle?.let { AppPage.User(it, (userPart ?: UserPart.Overview).toCore(), listId) }?.takeIf { page ->
                webPathToPage(page.toWebPath()) == page
            }
        PageKind.Settings -> AppPage.Settings(settings?.toSettingsSection())
        PageKind.SignIn -> AppPage.SignIn
        PageKind.About -> AppPage.About
        PageKind.Changelog -> version?.let { it.toRelease() ?: return null } ?: AppPage.Changelog()
        PageKind.Roadmap -> AppPage.Roadmap
        PageKind.Links -> AppPage.Links
    }
}

/** The changelog page of the release [this] names, or null when it is not a version the route table reads. */
private fun String.toRelease(): AppPage.Changelog? =
    AppPage.Changelog(this).takeIf { page -> webPathToPage(page.toWebPath()) == page }

internal fun CoreLibrarySection.toFacade(): LibrarySection = LibrarySection.valueOf(name)

internal fun LibrarySection.toCore(): CoreLibrarySection = CoreLibrarySection.valueOf(name)

private fun String.toSettingsSection(): CoreSettingsSection? =
    CoreSettingsSection.entries.firstOrNull { section -> section.name == this }
