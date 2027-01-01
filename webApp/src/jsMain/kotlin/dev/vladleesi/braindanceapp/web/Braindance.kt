// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.SessionReplacedListener
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.games.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRepo
import dev.vladleesi.braindanceapp.koin.coreModules
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.returnPathOrNull
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.navigation.webPathToPage
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.consumeBrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.usableWith
import dev.vladleesi.braindanceapp.ui.library.ImportViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.profile.OwnProfileViewModel
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.js.JsExport

/**
 * The build settings the web app starts with. [apiBaseUrl] is this environment's API: HTTPS, or plain HTTP on this
 * computer for an API run locally, or empty for a build without one, which sends no requests. [webOrigin] is the web
 * app's public HTTPS origin for share links, or empty when the build has none. [debug] turns on logging, which
 * production builds never do.
 */
@JsExport
data class WebConfig(
    val apiBaseUrl: String,
    val webOrigin: String,
    val staging: Boolean,
    val appVersion: String,
    val sourceCommit: String?,
    val debug: Boolean,
)

/**
 * Starts the app, once per page, which is what the graph supports. It checks [config], builds the data and sign-in
 * graph, and reads a sign-in or connect return from the address before anything else can rewrite it, removing it from
 * the address. Call it before the web app reads the address or renders. It throws when [config] is invalid.
 */
@JsExport
fun startBraindance(config: WebConfig): BraindanceWeb =
    createBraindance(config, WebServices(), browserReturn = consumeBrowserAuthReturn())

/** [startBraindance] with replaceable browser services and graph additions, for tests. */
internal fun createBraindance(
    config: WebConfig,
    services: WebServices,
    browserReturn: BrowserAuthReturn?,
    overrides: List<Module> = emptyList(),
): BraindanceWeb {
    validate(config)
    // Logs and HTTP logging stay off in production builds.
    if (config.debug) BLogger.enable()
    // Taken on every load, so a return path never outlives the return it was saved for.
    val returnTo = services.returnPath.take()
    val endpoints =
        AppEndpoints(
            apiBaseUrl = config.apiBaseUrl.trimEnd('/'),
            webOrigin = config.webOrigin,
            googleWebClientId = "",
            staging = config.staging,
        )
    // A build without an API starts and sends nothing (see noApiModule).
    val noApi = if (config.apiBaseUrl.isEmpty()) listOf(noApiModule) else emptyList()
    val library = libraryModule(CoroutineScope(SupervisorJob() + Dispatchers.Main))
    // The page's guard learns that its account was replaced through this (see PageCacheAccess.onAccountReplaced).
    val relay = ReplacedRelay()
    val replaced = module { single { relay } bind SessionReplacedListener::class }
    val modules =
        buildList {
            addAll(coreModules(endpoints, config.debug))
            add(library)
            add(replaced)
            addAll(noApi)
            addAll(overrides)
        }
    val koin = koinApplication { modules(modules) }.koin
    return BraindanceWeb(config, koin, services, browserReturn, returnTo)
}

/**
 * The app for one page: the address table, the state holders that live as long as the page, and a holder for each
 * screen that is opened. The web app disposes every screen holder it opens.
 */
@JsExport
class BraindanceWeb internal constructor(
    config: WebConfig,
    private val koin: Koin,
    private val services: WebServices,
    browserReturn: BrowserAuthReturn?,
    returnTo: String?,
) {
    private val origins = WebOrigins(config.apiBaseUrl, config.webOrigin, services.pageOrigin)

    // A return from a provider is for the next sign-in or Account page that opens, once.
    private var pendingSignIn: BrowserAuthReturn? = browserReturn?.takeIf { it !is BrowserAuthReturn.AccountReturn }
    private var pendingAccount: BrowserAuthReturn.AccountReturn? = browserReturn as? BrowserAuthReturn.AccountReturn
    private var pendingReturnTo: String? = returnTo?.takeIf { pendingSignIn != null }

    /** The sign-in page after a sign-in return, which must open first; null to open the page the address names. */
    val startPath: String? = if (pendingSignIn != null) AppPage.SignIn.toWebPath() else null

    val routes: Routes = Routes()
    val session: SessionHolder = SessionHolder(koin.get<AuthRepository>())
    val search: SearchHolder =
        SearchHolder { GameSearchViewModel(koin.get<GameSearchRepo>(), analytics = koin.get<Analytics>()) }

    /** The import of games into the library, which keeps the picks while the player is elsewhere. */
    val gameImport: ImportHolder = ImportHolder(koin.get<ImportViewModel>())

    /** What visit counting asks of the shared code: the stored answer, the shared events, and the names of pages. */
    val analytics: WebAnalytics = WebAnalytics(koin.get<AnalyticsGate>(), config.webOrigin)
    val authRules: AuthRules = AuthRules()
    val links: ProjectLinks = ProjectLinks()
    val build: BuildInfo = BuildInfo(config.appVersion, config.staging, config.sourceCommit)

    /** The latest library notice, with Undo, for the whole page. */
    val libraryNotices: LibraryNotices = LibraryNotices(koin.get<LibraryRepository>(), koin.get<LibraryScope>().scope)

    val libraryRules: LibraryFormRules = LibraryFormRules()

    val toastRules: ToastRules = ToastRules()

    val profileRules: ProfileFormRules = ProfileFormRules()

    /** Where the account menu's profile row goes: the player's own page once they have a username, otherwise null. */
    val ownProfile: OwnProfileLink =
        HolderScope().let { scope ->
            OwnProfileLink(
                scope,
                scope.viewModel(
                    "own-profile",
                ) { OwnProfileViewModel(koin.get<ProfileRepository>(), koin.get<AuthRepository>()) },
            )
        }

    /** The three answers the page's back and forward cache guard (TypeScript) asks of the session. */
    val pageCache: PageCacheAccess =
        PageCacheAccess(
            koin.get<AuthRepository>(),
            koin.get<SessionManager>(),
            services.signedInMarker,
            koin.get<ReplacedRelay>(),
        )

    fun openHome(): HomeScreen = HomeScreen(koin.get<HomeRepo>(), koin.get<GamerPowerRepo>(), origins)

    fun openDiscover(): DiscoverScreen = DiscoverScreen(koin.get<HomeRepo>())

    fun openList(kind: ListKind): ListScreen =
        ListScreen(kind, koin.get<HomeRepo>(), koin.get<GamerPowerRepo>(), origins)

    fun openGame(id: Int): GameScreen =
        GameScreen(
            id.checkedId(),
            koin.get<GameDetailsRepo>(),
            koin.get<LibraryRepository>(),
            koin.get<GameLogs>(),
            origins,
        )

    /** One part of the library: the collection, a status, the wishlist, or the overview of lists. */
    fun openLibrary(section: LibrarySection): LibraryScreen =
        LibraryScreen(section, koin.get<LibraryRepository>(), koin.get<KnownGames>())

    /** The list with [id], a canonical lowercase UUID. Any other value is a programming error. */
    fun openLibraryList(id: String): LibraryListScreen {
        require(LibraryRules.isListId(id)) { "Not a list ID" }
        val library = koin.get<LibraryRepository>()
        return LibraryListScreen(id, library, koin.get<RemoteLibraryRepository>(), origins) {
            LibraryListViewModel(id, library, koin.get<ProfileRepository>(), koin.get<KnownGames>())
        }
    }

    /** Someone's public profile or one part of it. [handle] and [listId] are checked as the route table does. */
    fun openUser(
        handle: String,
        part: UserPart,
        listId: String?,
    ): UserScreen {
        val page = AppPage.User(handle, part.toCore(), listId)
        require(webPathToPage(page.toWebPath()) == page) { "Not a profile address" }
        return UserScreen(page, koin.get<ProfileRepository>(), koin.get<AuthRepository>(), origins)
    }

    /** Settings' Public profile part. */
    fun openProfileSettings(): ProfileSettingsScreen =
        ProfileSettingsScreen(
            koin.get<ProfileRepository>(),
            koin.get<AuthRepository>(),
            koin.get<Analytics>(),
        )

    fun openGiveaway(id: Int): GiveawayScreen = GiveawayScreen(id.checkedId(), koin.get<GamerPowerRepo>(), origins)

    fun openAbout(): AboutScreen = AboutScreen(koin.get<ChannelVideoRepo>(), origins)

    fun openEvents(): EventsScreen = EventsScreen(koin.get<HomeRepo>(), origins)

    fun openEvent(id: Int): EventScreen = EventScreen(id.checkedId(), koin.get<HomeRepo>(), origins)

    /**
     * The sign-in page. [returnTo] is the app path of the page the person came from, where they go once signed in; an
     * address that is not an app page is ignored. After a return from a provider, the page saved before leaving wins.
     */
    fun openSignIn(returnTo: String?): SignInScreen {
        val marker =
            pendingSignIn?.let { marker ->
                // The address only hints at the methods. This browser shows the ones it can use.
                if (marker is BrowserAuthReturn.SecondFactor) {
                    marker.copy(methods = marker.methods.usableWith(services.credentials.supportsPasskeys))
                } else {
                    marker
                }
            }
        val next = pendingReturnTo ?: returnPathOrNull(returnTo)
        pendingSignIn = null
        pendingReturnTo = null
        return SignInScreen(koin.get<AuthRepository>(), koin.get<ProfileRepository>(), marker, next, services)
    }

    fun openAccount(): AccountScreen {
        val marker = pendingAccount
        pendingAccount = null
        return AccountScreen(koin.get<AuthRepository>(), marker, services)
    }

    /**
     * Stops the page-wide holders and closes the graph. Koin keeps a `single` inside its module, which the core module
     * declares once for the whole page, so a graph must be closed before another one starts, as tests do.
     */
    internal fun close() {
        session.dispose()
        search.dispose()
        gameImport.dispose()
        libraryNotices.dispose()
        ownProfile.dispose()
        // Cancels what the library still sends: the page is gone, so nothing is left to tell.
        koin.get<RemoteLibraryRepository>().close()
        koin.get<LibraryScope>().scope.cancel()
        koin.close()
    }
}

// An app version such as 0.39.0 and a commit hash have well under this many characters.
private const val MAX_CONFIG_VALUE_LENGTH = 64
private val LocalHttpUrl = Regex("""^http://(localhost|127\.0\.0\.1)(:\d{1,5})?(/.*)?$""")
private val HttpsOrigin = Regex("""^https://[A-Za-z0-9.-]+(:\d{1,5})?$""")
private val CommitHash = Regex("^[0-9a-f]{1,40}$")

private fun validate(config: WebConfig) {
    val api = config.apiBaseUrl.trim()
    // Only an empty setting means "no API". Anything else must be a usable address.
    require(config.apiBaseUrl.isEmpty() || api.startsWith("https://") || LocalHttpUrl.matches(api)) {
        "The API URL must be empty, HTTPS, or HTTP on this computer for an API run locally"
    }
    require(config.webOrigin.isEmpty() || HttpsOrigin.matches(config.webOrigin)) {
        "The web origin must be empty or an HTTPS origin"
    }
    require(config.appVersion.isNotBlank() && config.appVersion.length <= MAX_CONFIG_VALUE_LENGTH) {
        "The app version must be set"
    }
    require(config.sourceCommit == null || CommitHash.matches(config.sourceCommit)) {
        "The source commit must be a commit hash"
    }
}

/** [this] as an item ID: a whole positive number, which JavaScript callers do not always pass. */
internal fun Int.checkedId(): Int {
    require(isWholeId()) { "Not an item ID" }
    return this
}

internal fun Int.isWholeId(): Boolean = this > 0 && toDouble() % 1.0 == 0.0
