// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.navigation.webPathToPage
import kotlin.js.JsExport
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection as CoreLibrarySection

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
    Profile,
    SignIn,
    Account,
    About,

    /** The release notes: the latest release, or the one named by [PageRef.version]. */
    Changelog,
    Roadmap,
}

/**
 * A page with its [id] for the pages of one game, giveaway, or event, its [section] for a library page, its [listId]
 * for one list, and its [version] for one release in the changelog. Each other value is null.
 */
@JsExport
class PageRef internal constructor(
    val kind: PageKind,
    val id: Int?,
    val section: LibrarySection? = null,
    val listId: String? = null,
    val version: String? = null,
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

    fun profile(): String = AppPage.Profile.toWebPath()

    fun signIn(): String = AppPage.SignIn.toWebPath()

    fun account(): String = AppPage.Account.toWebPath()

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
        AppPage.Profile -> PageRef(PageKind.Profile, null)
        AppPage.SignIn -> PageRef(PageKind.SignIn, null)
        AppPage.Account -> PageRef(PageKind.Account, null)
        AppPage.About -> PageRef(PageKind.About, null)
        is AppPage.Changelog -> PageRef(PageKind.Changelog, null, version = version)
        AppPage.Roadmap -> PageRef(PageKind.Roadmap, null)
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
        PageKind.Profile -> AppPage.Profile
        PageKind.SignIn -> AppPage.SignIn
        PageKind.Account -> AppPage.Account
        PageKind.About -> AppPage.About
        PageKind.Changelog -> version?.let { it.toRelease() ?: return null } ?: AppPage.Changelog()
        PageKind.Roadmap -> AppPage.Roadmap
    }
}

/** The changelog page of the release [this] names, or null when it is not a version the route table reads. */
private fun String.toRelease(): AppPage.Changelog? =
    AppPage.Changelog(this).takeIf { page -> webPathToPage(page.toWebPath()) == page }

internal fun CoreLibrarySection.toFacade(): LibrarySection = LibrarySection.valueOf(name)

internal fun LibrarySection.toCore(): CoreLibrarySection = CoreLibrarySection.valueOf(name)
