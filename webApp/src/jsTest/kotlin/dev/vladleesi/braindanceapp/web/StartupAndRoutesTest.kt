// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.models.games.GameKind
import dev.vladleesi.braindanceapp.domain.games.OverviewHighlight
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath.Companion.RETURN_PATH_KEY
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.viewmodels.GameBadge
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsiteType
import dev.vladleesi.braindanceapp.utils.StoreType
import kotlinx.browser.window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
internal class StartupAndRoutesTest : FacadeTest() {
    private val routes = Routes()

    @Test
    fun everyPageResolvesToItsCanonicalAddress() {
        mapOf(
            "/" to "/",
            "/discover" to "/discover",
            "/popular" to "/popular",
            "/anticipated" to "/anticipated",
            "/giveaways" to "/giveaways",
            "/games/1942" to "/games/1942",
            "/game/1942" to "/games/1942",
            "/giveaway/7" to "/giveaway/7",
            "/events" to "/events",
            "/events/3" to "/events/3",
            "/releases" to "/releases",
            "/news" to "/news",
            "/library" to "/library",
            "/library/playing" to "/library/playing",
            "/library/lists" to "/library/lists",
            "/lists/4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b" to "/lists/4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b",
            "/profile" to "/profile",
            "/sign-in" to "/sign-in",
            "/account" to "/account",
            "/all-time" to "/all-time",
            "/popular/" to "/popular",
            "/games/1942/" to "/games/1942",
        ).forEach { (path, canonical) ->
            val page = routes.resolve(path) ?: error("unresolved $path")
            assertEquals(canonical, routes.canonicalPath(page), path)
        }
        assertEquals(PageKind.Game, routes.resolve("/game/1942")?.kind)
        assertEquals(1942, routes.resolve("/game/1942")?.id)
        assertEquals(PageKind.Event, routes.resolve("/events/3")?.kind)
        assertEquals(PageKind.AllTime, routes.resolve("/all-time")?.kind)
        assertEquals(LibrarySection.Wishlist, routes.resolve("/library/wishlist")?.section)
        assertEquals(PageKind.LibraryList, routes.resolve("/lists/4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b")?.kind)
        assertEquals(
            "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b",
            routes.resolve("/lists/4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b")?.listId,
        )
    }

    @Test
    fun anAddressTheAppDoesNotServeResolvesToNothing() {
        listOf(
            "",
            "games/1",
            "/nope",
            "/games/0",
            "/games/-1",
            "/games/abc",
            "/games/99999999999",
            "//",
            "/lists",
            "/lists/abc",
            "/lists/4B1F3A2E-0C5D-4E6F-8A7B-9C0D1E2F3A4B",
            "/lists/00000000-0000-0000-0000-000000000000",
            "/library/other",
            "https://evil.example/",
            "/" + "a".repeat(5_000),
        ).forEach { path -> assertNull(routes.resolve(path), path.take(40)) }
    }

    @Test
    fun theBuildersWriteTheSameAddressesAsTheTable() {
        assertEquals("/", routes.home())
        assertEquals("/discover", routes.discover())
        assertEquals("/popular", routes.list(ListKind.Popular))
        assertEquals("/anticipated", routes.list(ListKind.Anticipated))
        assertEquals("/giveaways", routes.list(ListKind.Giveaways))
        assertEquals("/all-time", routes.list(ListKind.AllTime))
        assertEquals("/games/5", routes.game(5))
        assertEquals("/giveaway/5", routes.giveaway(5))
        assertEquals("/events", routes.events())
        assertEquals("/events/5", routes.event(5))
        assertEquals("/library/dropped", routes.librarySection(LibrarySection.Dropped))
        assertEquals("/library", routes.librarySection(LibrarySection.All))
        assertEquals(
            "/lists/4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b",
            routes.libraryList("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"),
        )
        assertEquals("/library", routes.libraryList("not-a-list"), "a value that is not a list ID is not an address")
        assertEquals(
            listOf("/profile", "/sign-in", "/account", "/releases", "/news", "/library"),
            listOf(
                routes.profile(),
                routes.signIn(),
                routes.account(),
                routes.releases(),
                routes.news(),
                routes.library(),
            ),
        )
    }

    @Test
    fun anInvalidConfigurationStopsTheStart() {
        listOf(
            testConfig(apiBaseUrl = "http://api.example.com"),
            testConfig(apiBaseUrl = "javascript:alert(1)"),
            // Only the empty setting means no API: blank, relative, and other schemes are mistakes.
            testConfig(apiBaseUrl = " "),
            testConfig(apiBaseUrl = "api.example.com"),
            testConfig(apiBaseUrl = "//api.example.com"),
            testConfig(apiBaseUrl = "ftp://api.example.com"),
            testConfig(apiBaseUrl = "http://192.168.0.2:8081"),
            testConfig(webOrigin = "http://app.example.com"),
            testConfig(webOrigin = "https://app.example.com/path"),
            WebConfig(TEST_API, TEST_WEB, true, "", null, false),
            WebConfig(TEST_API, TEST_WEB, true, "0.39.0", "not a hash", false),
        ).forEach { config ->
            assertFailsWith<IllegalArgumentException> {
                createBraindance(config, WebServices(credentials = FakeCredentials()), null)
            }
        }
    }

    @Test
    fun anApiOnThisComputerAndAnEmptyWebOriginAreAccepted() {
        val app =
            createBraindance(
                testConfig(apiBaseUrl = "http://localhost:8081", webOrigin = ""),
                WebServices(credentials = FakeCredentials()),
                null,
            )
        assertEquals("0.39.0", app.build.version)
        app.close()
    }

    /**
     * A build without an API, such as a pull request's: the app starts, the browser is asked for nothing, and each
     * screen shows its ordinary failure. The graph's own client is used, with no mock in its place.
     */
    @Test
    fun aBuildWithoutAnApiStartsAndSendsNothing() =
        runFacadeTest {
            val fetches = countFetches()
            try {
                val app =
                    createBraindance(testConfig(apiBaseUrl = ""), WebServices(credentials = FakeCredentials()), null)
                        .alsoDisposeLater { close() }
                val home = app.openHome().alsoDisposeLater { dispose() }
                val signIn = app.openSignIn(null).alsoDisposeLater { dispose() }
                runCurrent()
                signIn.setEmail("ann@example.com")
                signIn.continueWithEmail()
                signIn.signIn("a password")
                runCurrent()

                val view = home.state.get()
                listOf(view.popular, view.anticipated, view.giveaways, view.events).forEach { shelf ->
                    assertEquals(LoadStatus.Failed, shelf.status)
                    assertEquals(ErrorKind.Network, shelf.error)
                }
                assertEquals(
                    AuthProblemCode.Network,
                    signIn.state
                        .get()
                        .problem
                        ?.code,
                )
                assertEquals(0, fetches(), "the browser was asked for nothing")
            } finally {
                restoreFetch()
            }
        }

    @Test
    fun startingTheAppSendsNoRequest() =
        runFacadeTest {
            app { json("[]") }
            // Work the start leaves on the default dispatcher runs before this continues there, and a request it
            // sends reaches the mock backend on the test scheduler.
            withContext(Dispatchers.Default) { yield() }
            advanceUntilIdle()
            assertEquals(emptyList(), requests)
        }

    @Test
    fun theOpenersRefuseAnIdThatIsNotAWholePositiveNumber() =
        runFacadeTest {
            val app = app { json("[]") }

            listOf(0, -1, 1.5.unsafeCast<Int>()).forEach { id ->
                assertFailsWith<IllegalArgumentException> { app.openGame(id) }
                assertFailsWith<IllegalArgumentException> { app.openGiveaway(id) }
                assertFailsWith<IllegalArgumentException> { app.openEvent(id) }
            }
        }

    @Test
    fun aSignInReturnOpensSignInFirstWithThePageSavedBeforeLeaving() =
        runFacadeTest {
            BrowserReturnPath().save("/games/42")

            val app = app(browserReturn = BrowserAuthReturn.Failed(AuthProblem.Unavailable)) { json("[]") }

            assertEquals("/sign-in", app.startPath)
            assertNull(window.sessionStorage.getItem(RETURN_PATH_KEY), "taken at startup")
            val screen = app.openSignIn("/popular").alsoDisposeLater { dispose() }
            assertEquals("/games/42", screen.state.get().nextPath)
            assertEquals(
                AuthProblemCode.Unavailable,
                screen.state
                    .get()
                    .problem
                    ?.code,
            )
            val again = app.openSignIn("/popular").alsoDisposeLater { dispose() }
            assertEquals("/popular", again.state.get().nextPath, "the return is used once")
            assertNull(again.state.get().problem)
        }

    @Test
    fun aSavedPageWithoutAReturnIsDropped() =
        runFacadeTest {
            BrowserReturnPath().save("/games/42")

            val app = app { json("[]") }

            assertNull(app.startPath)
            assertNull(window.sessionStorage.getItem(RETURN_PATH_KEY))
            assertEquals(
                "/",
                app
                    .openSignIn(null)
                    .alsoDisposeLater { dispose() }
                    .state
                    .get()
                    .nextPath,
            )
        }

    @Test
    fun aConnectReturnGoesToTheAccountPageOnceWithoutOpeningSignIn() =
        runFacadeTest {
            val app = app(browserReturn = BrowserAuthReturn.AccountReturn.Linked("google")) { json("{}") }

            assertNull(app.startPath)
            val account = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(AccountNoticeKind.ProviderConnected, account.state.get().notice)
            val again = app.openAccount().alsoDisposeLater { dispose() }
            assertNull(again.state.get().notice)
        }

    @Test
    fun theThemeIsRestoredAndKept() {
        val stored = mutableMapOf("braindance.lightTheme" to "true")
        val storage =
            object : PreferenceStorage {
                override fun get(key: String) = stored[key]

                override fun set(
                    key: String,
                    value: String,
                ) {
                    stored[key] = value
                }

                override fun remove(key: String) {
                    stored.remove(key)
                }
            }
        val theme = ThemeHolder(storage)
        assertEquals(ThemeKind.Light, theme.state.get().mode, "the legacy flag still counts")

        theme.choose(ThemeKind.System)

        assertEquals(ThemeKind.System, theme.state.get().mode)
        assertNull(theme.state.get().lightOverride)
        assertEquals("system", stored["braindance.theme"])
        assertEquals(
            ThemeKind.Dark,
            ThemeHolder(storage)
                .also { it.choose(ThemeKind.Dark) }
                .state
                .get()
                .mode,
        )
        assertEquals(false, ThemeHolder(storage).state.get().lightOverride)
    }

    @Test
    fun everyKeyOfTheCoreModuleHasAWebKey() {
        // The facade maps these by name; a key added in the core module must be added here too.
        GameKind.entries.forEach { it.toKey() }
        GameWebsiteType.entries.forEach { WebsiteKind.valueOf(it.name) }
        StoreType.entries.forEach { StoreKey.valueOf(it.name) }
        GameBadge.Status.entries.forEach { GameStatusKey.valueOf(it.name) }
        OverviewHighlight.PlayStyle.entries.forEach { PlayStyleKey.valueOf(it.name) }
        assertEquals(GameKind.entries.size, GameKindKey.entries.size)
    }

    @Test
    fun imagesComeOnlyFromHttpsOrTheConfiguredApi() {
        val context = ViewContext("http://localhost:8081", "", TEST_WEB)

        assertEquals("https://images.example/a.jpg", context.imageUrl("https://images.example/a.jpg"))
        assertEquals("http://localhost:8081/v1/image?x=1", context.imageUrl("http://localhost:8081/v1/image?x=1"))
        listOf(
            "http://localhost:9999/a.jpg",
            "http://images.example/a.jpg",
            "javascript:alert(1)",
            "data:image/png;base64,AAAA",
            "https://user:pass@images.example/a.jpg",
            "",
            null,
        ).forEach { url -> assertNull(context.imageUrl(url), "$url") }
    }

    @Test
    fun aCoverHasIgdbsSmallerSizesBesideThe720pOne() {
        val cover = coverSources("https://images.igdb.com/igdb/image/upload/t_720p/abc.webp")

        assertEquals("https://images.igdb.com/igdb/image/upload/t_720p/abc.webp", cover?.src)
        assertEquals(
            "https://images.igdb.com/igdb/image/upload/t_cover_small_2x/abc.webp 180w, " +
                "https://images.igdb.com/igdb/image/upload/t_cover_big/abc.webp 264w, " +
                "https://images.igdb.com/igdb/image/upload/t_720p/abc.webp 540w",
            cover?.srcSet,
        )
        assertEquals(
            "https://images.igdb.com/igdb/image/upload/t_cover_small_2x/abc.webp 180w, " +
                "https://images.igdb.com/igdb/image/upload/t_cover_big/abc.webp 264w",
            cover?.compactSrcSet,
            "the compact list never offers the 540w size",
        )
        assertNull(coverSources(""))
        assertNull(coverSources("http://images.igdb.com/t_720p/abc.webp"))
        assertNull(coverSources("https://elsewhere.example/a.webp")?.srcSet)
        assertNull(coverSources("https://elsewhere.example/a.webp")?.compactSrcSet)
    }
}

private var originalFetch: dynamic = null

/** Replaces the browser's `fetch` with one that counts its calls and fails them, and returns the count. */
private fun countFetches(): () -> Int {
    originalFetch = js("globalThis.fetch")
    var calls = 0
    setFetch { _: dynamic, _: dynamic ->
        calls++
        rejected()
    }
    return { calls }
}

private fun restoreFetch() {
    setFetch(originalFetch)
}

private fun setFetch(fetch: dynamic) {
    js("globalThis.fetch = fetch")
}

private fun rejected(): dynamic = js("Promise.reject(new TypeError('Failed to fetch'))")
