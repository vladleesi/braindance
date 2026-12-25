// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.RefreshLock
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath.Companion.RETURN_PATH_KEY
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.events.EventCardModel
import dev.vladleesi.braindanceapp.ui.events.EventDateLabel
import dev.vladleesi.braindanceapp.ui.events.EventStatus
import dev.vladleesi.braindanceapp.ui.game.GameBadge
import dev.vladleesi.braindanceapp.ui.game.GameWebsiteType
import dev.vladleesi.braindanceapp.ui.game.OverviewHighlight
import dev.vladleesi.braindanceapp.ui.game.RelatedGame
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.utils.StoreType
import kotlinx.browser.window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.koin.dsl.module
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
            "/settings" to "/settings",
            "/settings/profile" to "/settings/profile",
            "/settings/security" to "/settings/security",
            "/settings/appearance" to "/settings/appearance",
            // The pages Settings replaced open it, and their address is rewritten to the new one.
            "/profile" to "/settings",
            "/account" to "/settings/security",
            "/sign-in" to "/sign-in",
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
        assertEquals(PageKind.Settings, routes.resolve("/settings")?.kind)
        assertEquals(null, routes.resolve("/settings")?.settings)
        assertEquals(null, routes.resolve("/profile")?.settings)
        assertEquals("Security", routes.resolve("/settings/security")?.settings)
        assertEquals("Security", routes.resolve("/account")?.settings)
        assertEquals("Appearance", routes.resolve("/settings/appearance")?.settings)
        assertEquals(PageKind.About, routes.resolve("/about")?.kind)
        assertEquals(PageKind.Roadmap, routes.resolve("/roadmap")?.kind)
        assertEquals(PageKind.Links, routes.resolve("/links")?.kind)
        assertEquals(PageKind.Links, routes.resolve("/links/")?.kind)
        assertEquals(PageKind.Changelog, routes.resolve("/changelog")?.kind)
        assertEquals(null, routes.resolve("/changelog")?.version)
        assertEquals("0.39.0", routes.resolve("/changelog/0.39.0")?.version)
        assertEquals("/changelog/0.39.0", routes.resolve("/changelog/0.39.0")?.let(routes::canonicalPath))
    }

    @Test
    fun aReleaseAddressIsWrittenOnlyForAVersion() {
        assertEquals("/changelog/0.39.0", routes.changelog("0.39.0"))
        assertEquals("/changelog", routes.changelog(null))
        for (notAVersion in listOf("", "0.39", "v0.39.0", "0.39.0/../..", "../account")) {
            assertEquals("/changelog", routes.changelog(notAVersion), notAVersion)
        }
        assertEquals("/about", routes.about())
        assertEquals("/roadmap", routes.roadmap())
        assertEquals("/links", routes.links())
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
            "/settings/other",
            "/settings/Profile",
            "/settings/profile/x",
            "/settingsx",
            "/account/x",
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
            listOf("/settings", "/settings/profile", "/settings/security", "/settings/appearance", "/sign-in"),
            listOf(
                routes.settings(),
                routes.settingsPart("Profile"),
                routes.settingsPart("Security"),
                routes.settingsPart("Appearance"),
                routes.signIn(),
            ),
        )
        assertEquals("/settings", routes.settingsPart("Other"), "a name that is no part is Settings itself")
        assertEquals(
            listOf("/releases", "/news", "/library"),
            listOf(routes.releases(), routes.news(), routes.library()),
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
                    createBraindance(
                        testConfig(apiBaseUrl = ""),
                        WebServices(credentials = FakeCredentials()),
                        null,
                        // The browser's Web Locks settle in real time, which the test scheduler never reaches.
                        overrides = listOf(module { single<RefreshLock> { RefreshLock.None } }),
                    ).alsoDisposeLater { close() }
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
    fun aConnectReturnGoesToSecurityOnceWithoutOpeningSignIn() =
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
        val origins = WebOrigins("http://localhost:8081", "", TEST_WEB)

        assertEquals("https://images.example/a.jpg", origins.imageUrl("https://images.example/a.jpg"))
        assertEquals("http://localhost:8081/v1/image?x=1", origins.imageUrl("http://localhost:8081/v1/image?x=1"))
        listOf(
            "http://localhost:9999/a.jpg",
            "http://images.example/a.jpg",
            "javascript:alert(1)",
            "data:image/png;base64,AAAA",
            "https://user:pass@images.example/a.jpg",
            "",
            null,
        ).forEach { url -> assertNull(origins.imageUrl(url), "$url") }
    }

    @Test
    fun anUnsafeCoverAddressNeverReachesTypeScriptAsAnImageOrASize() {
        listOf(
            "http://images.igdb.com/igdb/image/upload/t_720p/a.jpg",
            "javascript:alert(1)",
            "data:image/svg+xml,%3Csvg%3E",
            "//images.igdb.com/igdb/image/upload/t_720p/a.jpg",
            "https://user:pass@images.igdb.com/igdb/image/upload/t_720p/a.jpg",
            "",
            null,
        ).forEach { url ->
            assertNull(coverSources(url), "$url")
            assertNull(GameCard(GameCardModel(1, "G", url.orEmpty())).image, "$url")
            assertNull(RelatedRow(RelatedGame(1, "G", GameKind.GAME, null, url.orEmpty())).cover, "$url")
            assertNull(EventCard(eventModel(logoUrl = url.orEmpty())).logo, "$url")
        }
    }

    private fun eventModel(logoUrl: String) =
        EventCardModel(
            id = 1,
            name = "E",
            logoUrl = logoUrl,
            status = EventStatus.LIVE,
            cardDate = EventDateLabel.Today("1:00 PM"),
            startDate = "Dec 1, 2026",
        )

    @Test
    fun theTwoDayFactsReachTheCards() {
        assertEquals("2026-12-13", EventCard(eventModel(logoUrl = "").copy(startDateIso = "2026-12-13")).startDateIso)
        val origins = WebOrigins("http://localhost:8081", "", TEST_WEB)
        val giveaway = GiveawayItemModel(1, "", "G", "", "1 day", emptyList(), "Game", endsTomorrow = true)
        assertEquals(true, origins.giveawayCard(giveaway).endsTomorrow)
        assertEquals(false, origins.giveawayCard(giveaway.copy(endsTomorrow = false)).endsTomorrow)
    }

    // Owner 2026-12-25: the original logos were 3 MB of Home, so the web asks for the sizes it draws. Both keep the
    // logo's shape: IGDB crops a square logo at its screenshot sizes.
    @Test
    fun anEventsLogoHasTheTwoSizesTheWebDrawsAndNeverTheOriginal() {
        val upload = "https://images.igdb.com/igdb/image/upload"
        val logo = EventCard(eventModel(logoUrl = "$upload/t_original/el17u.webp")).logo

        assertEquals("$upload/t_720p/el17u.webp", logo?.src)
        assertEquals(
            listOf(
                ImageSize.EventLogoBig2x to "$upload/t_cover_big_2x/el17u.webp",
                ImageSize.EventLogoP720 to "$upload/t_720p/el17u.webp",
            ),
            logo?.variants?.map { it.size to it.url },
        )
        val other = EventCard(eventModel(logoUrl = "https://example.com/show.webp")).logo
        assertEquals("https://example.com/show.webp", other?.src)
        assertEquals(0, other?.variants?.size)
    }

    @Test
    fun aCoverHasIgdbsSmallerSizesBesideThe720pOne() {
        val cover = coverSources("https://images.igdb.com/igdb/image/upload/t_720p/abc.webp")

        assertEquals("https://images.igdb.com/igdb/image/upload/t_720p/abc.webp", cover?.src)
        assertEquals(
            listOf(
                ImageSize.CoverSmall2x to "https://images.igdb.com/igdb/image/upload/t_cover_small_2x/abc.webp",
                ImageSize.CoverBig to "https://images.igdb.com/igdb/image/upload/t_cover_big/abc.webp",
                ImageSize.CoverP720 to "https://images.igdb.com/igdb/image/upload/t_720p/abc.webp",
            ),
            cover?.variants?.map { it.size to it.url },
        )
        assertNull(coverSources(""))
        assertNull(coverSources("http://images.igdb.com/t_720p/abc.webp"))
        assertEquals(0, coverSources("https://elsewhere.example/a.webp")?.variants?.size, "another host has one size")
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
