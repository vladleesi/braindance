// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.repository.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.repository.GameSearchRepo
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.koin.coreModules
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.returnPathOrNull
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.consumeBrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.usableWith
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import kotlin.js.JsExport
import kotlin.time.Clock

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
    FixtureImages.configure(config.apiBaseUrl)
    // Logs and HTTP logging stay off in production builds.
    if (config.debug) BLogger.enable()
    // The Compose web app's collapsed sidebar; nothing reads it any more.
    services.preferences.remove(SIDEBAR_COLLAPSED_KEY)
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
    val koin = koinApplication { modules(coreModules(endpoints, config.debug) + library + noApi + overrides) }.koin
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
    private val context = ViewContext(config.apiBaseUrl, config.webOrigin, services.pageOrigin)

    // A return from a provider is for the next sign-in or Account page that opens, once.
    private var pendingSignIn: BrowserAuthReturn? = browserReturn?.takeIf { it !is BrowserAuthReturn.AccountReturn }
    private var pendingAccount: BrowserAuthReturn.AccountReturn? = browserReturn as? BrowserAuthReturn.AccountReturn
    private var pendingReturnTo: String? = returnTo?.takeIf { pendingSignIn != null }

    /** The sign-in page after a sign-in return, which must open first; null to open the page the address names. */
    val startPath: String? = if (pendingSignIn != null) AppPage.SignIn.toWebPath() else null

    // A page restored from the browser's cache must not keep showing an account that signed out meanwhile.
    private val stopGuardingPageCache: () -> Unit =
        PageCacheGuard(
            account = koin.get<AuthRepository>().state::value,
            marker = services.signedInMarker,
            dropSession = koin.get<SessionManager>()::dropFromMemory,
            reload = services.reloadPage,
            pageCache = services.pageCache,
        ).start()

    val routes: Routes = Routes()
    val session: SessionHolder = SessionHolder(koin.get<AuthRepository>())
    val search: SearchHolder = SearchHolder(koin.get<GameSearchRepo>())
    val theme: ThemeHolder = ThemeHolder(services.preferences)
    val authRules: AuthRules = AuthRules()
    val links: ProjectLinks = ProjectLinks()
    val share: ShareLinks = ShareLinks(config.webOrigin)
    val build: BuildInfo = BuildInfo(config.appVersion, config.staging, config.sourceCommit)

    /** The latest library notice, with Undo, for the whole page. */
    val libraryNotices: LibraryNotices = LibraryNotices(koin.get<LibraryRepository>(), koin.get<LibraryScope>().scope)

    /** The player's choice of grid or list, the only thing about the library kept in the browser. */
    val libraryView: LibraryViewHolder = LibraryViewHolder(services.preferences)
    val libraryRules: LibraryFormRules = LibraryFormRules()

    fun openHome(): HomeScreen = HomeScreen(koin.get<HomeRepo>(), koin.get<GamerPowerRepo>(), context)

    fun openDiscover(): DiscoverScreen = DiscoverScreen(koin.get<HomeRepo>())

    fun openList(kind: ListKind): ListScreen =
        ListScreen(kind, koin.get<HomeRepo>(), koin.get<GamerPowerRepo>(), context)

    fun openGame(id: Int): GameScreen =
        GameScreen(id.checkedId(), koin.get<GameDetailsRepo>(), koin.get<LibraryRepository>(), context)

    /** One part of the library: the collection, a status, the wishlist, or the overview of lists. */
    fun openLibrary(section: LibrarySection): LibraryScreen =
        LibraryScreen(section, koin.get<LibraryRepository>(), context)

    /** The list with [id], a canonical lowercase UUID. Any other value is a programming error. */
    fun openLibraryList(id: String): LibraryListScreen {
        require(LibraryRules.isListId(id)) { "Not a list ID" }
        return LibraryListScreen(id, koin.get<LibraryRepository>(), context)
    }

    fun openGiveaway(id: Int): GiveawayScreen = GiveawayScreen(id.checkedId(), koin.get<GamerPowerRepo>(), context)

    fun openEvents(): EventsScreen = EventsScreen(koin.get<HomeRepo>(), context)

    fun openEvent(id: Int): EventScreen = EventScreen(id.checkedId(), koin.get<HomeRepo>(), context)

    /** This week for the Releases preview, read from the clock and named in the browser's language when called. */
    fun releaseWeek(): ReleaseWeek = releaseWeek(today = Clock.System.todayIn(TimeZone.currentSystemDefault()))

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
        return SignInScreen(koin.get<AuthRepository>(), marker, next, services)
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
        stopGuardingPageCache()
        session.dispose()
        search.dispose()
        libraryNotices.dispose()
        // Cancels what the library still sends: the page is gone, so nothing is left to tell.
        koin.get<RemoteLibraryRepository>().close()
        koin.get<LibraryScope>().scope.cancel()
        koin.close()
    }
}

private const val SIDEBAR_COLLAPSED_KEY = "braindance.sidebarCollapsed"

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
