// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.fixtures

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.Outcome
import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import dev.vladleesi.braindanceapp.data.games.FeedPage
import dev.vladleesi.braindanceapp.data.games.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.games.SearchPage
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRemote
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRepo
import dev.vladleesi.braindanceapp.ui.game.mediaGallery
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.imageHttpClient
import dev.vladleesi.braindanceapp.utils.largeCoverUrlAtOrNull
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import dev.vladleesi.braindanceapp.utils.utcDateOrNull
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.contentType
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock

/** Fixture builds serve every screen offline from sample data that follows the API contract. */
class ApiFixtureEngineTest {
    private val dispatcher = StandardTestDispatcher()
    private val client =
        BackendClient.build(
            debugHttpLogging = false,
            baseUrl = API_FIXTURES_BASE_URL,
            engine = createApiFixtureEngine(dispatcher),
        )
    private val homeRepo = HomeRepo(GamesRemote(client))
    private val detailsRepo = GameDetailsRepo(GamesRemote(client))
    private val giveawaysRepo = GamerPowerRepo(GamerPowerRemote(client))
    private val searchRepo = GameSearchRepo(GamesRemote(client))
    private val channelVideoRepo = ChannelVideoRepo(ChannelVideoRemote(client))

    @Test
    fun everyListedGameOpensWithRecommendations() =
        runTest(dispatcher) {
            val trendingIds = homeRepo.trendingNow().successValue().map { it.id }
            val anticipatedIds = homeRepo.mostAnticipated(pageSize = ALL).successValue().mapNotNull { it.id }
            assertTrue(trendingIds.isNotEmpty() && anticipatedIds.isNotEmpty())
            for (id in (trendingIds + anticipatedIds).distinct()) {
                assertEquals(id, detailsRepo.gameDetails(id).successValue().id)
                val recommendations = detailsRepo.recommendations(id).successValue()
                assertTrue(recommendations.isNotEmpty() && recommendations.none { it.id == id })
                recommendations.forEach { game ->
                    val recommendedId = game.id ?: fail("Recommendation without an ID")
                    detailsRepo.gameDetails(recommendedId).successValue()
                }
            }
        }

    @Test
    fun sampleGameOnesFamilyOpensLikeTheApi() =
        runTest(dispatcher) {
            val game = detailsRepo.gameDetails(FIRST_GAME_ID).successValue()
            assertEquals(FIRST_GAME_ID, game.canonicalId)
            assertEquals(null, game.canonical, "a game is its own canonical game")
            val family = game.family ?: fail("No family")
            assertEquals(listOf(GameKind.EDITION, GameKind.UPDATE), family.variants.orEmpty().map { it.kind })
            assertEquals(listOf("Deluxe Edition", "Free Next-Gen Update"), family.variants.orEmpty().map { it.label })
            val members = family.variants.orEmpty() + family.extras.orEmpty() + family.otherVersions.orEmpty()
            assertEquals(4, members.size)
            for (member in members) {
                val entry = detailsRepo.gameDetails(member.id ?: fail("Member without an ID")).successValue()
                val variant = member.kind == GameKind.EDITION || member.kind == GameKind.UPDATE
                // Variants open their game; extras and other versions are games of their own with a parent.
                assertEquals(if (variant) FIRST_GAME_ID else member.id, entry.canonicalId, member.name)
                assertEquals(if (variant) FIRST_GAME_ID else null, entry.canonical?.id, member.name)
                if (!variant) assertEquals(FIRST_GAME_ID, entry.family?.parent?.id, member.name)
            }
            val bundleId =
                family.includedIn
                    .orEmpty()
                    .single()
                    .id ?: fail("Bundle without an ID")
            val bundle = detailsRepo.gameDetails(bundleId).successValue()
            assertEquals(
                listOf(FIRST_GAME_ID, FIRST_GAME_ID + 1),
                bundle.family
                    ?.contents
                    .orEmpty()
                    .map { it.id },
            )
            assertEquals(
                emptyList(),
                detailsRepo
                    .gameDetails(FIRST_GAME_ID + 2)
                    .successValue()
                    .family
                    ?.variants,
            )
        }

    @Test
    fun anticipatedFeedHonoursPageSize() =
        runTest(dispatcher) {
            assertEquals(3, homeRepo.mostAnticipated(pageSize = 3).successValue().size)
        }

    /** Compares answers by everything they hold: many of their types are plain classes, for the web's size. */
    private inline fun <reified T> assertSameData(
        expected: T,
        actual: T,
    ) = assertEquals(backendJson.encodeToString(expected), backendJson.encodeToString(actual))

    @Test
    fun feedsPageLikeTheApi() =
        runTest(dispatcher) {
            val popular = homeRepo.popularPage(page = 1).successValue()
            assertTrue(popular.items.isNotEmpty() && popular.isLast)
            assertSameData(homeRepo.trendingNow().successValue(), popular.items)
            assertTrue(
                homeRepo
                    .popularPage(page = 2)
                    .successValue()
                    .items
                    .isEmpty(),
            )

            val anticipated = homeRepo.anticipatedPage(page = 1).successValue()
            assertSameData(
                homeRepo.mostAnticipated(pageSize = HomeRepo.ANTICIPATED_PAGE_SIZE).successValue(),
                anticipated.items,
            )
            assertTrue(
                homeRepo
                    .anticipatedPage(page = 2)
                    .successValue()
                    .items
                    .isEmpty(),
            )
        }

    @Test
    fun popularOfAllTimePagesLikeTheApiUpToItsLimit() =
        runTest(dispatcher) {
            val loaded = mutableListOf<FeedPage<GameItem>>()
            do {
                loaded += homeRepo.allTimePage(loaded.size + 1).successValue()
            } while (!loaded.last().isLast)
            // Fifty-two sample games: two full pages, then a short one that ends the list.
            assertEquals(listOf(20, 20, 12), loaded.map { it.items.size })
            assertEquals(listOf(false, false, true), loaded.map { it.isLast })
            assertSameData(homeRepo.allTime().successValue(), loaded.first().items)
            val ids = loaded.flatMap { page -> page.items.mapNotNull { it.id } }
            assertEquals(ids.size, ids.toSet().size)
            ids.forEach { id -> detailsRepo.gameDetails(id).successValue() }
            assertEquals(DataError.Unknown, homeRepo.allTimePage(page = 6).failureError())
        }

    @Test
    fun aCardSaysWhatItsGamesDetailsHave() =
        runTest(dispatcher) {
            val cards = homeRepo.allTime().successValue().map { Triple(it.id, it.hasBackdrop, it.status) }
            val details =
                cards.map { (id) ->
                    val game = detailsRepo.gameDetails(checkNotNull(id)).successValue()
                    Triple(id, game.backdrop != null, game.status)
                }
            assertEquals(details, cards)
        }

    @Test
    fun topGamesOfTheYearAreTenOfTheCurrentYearAndTheyOpen() =
        runTest(dispatcher) {
            val top = homeRepo.topOfYear().successValue()
            assertEquals(
                Clock.System
                    .now()
                    .toLocalDateTime(TimeZone.UTC)
                    .year,
                top.year,
            )
            assertEquals(10, top.games.size)
            top.games.forEach { game -> detailsRepo.gameDetails(game.id ?: fail("Game without an ID")).successValue() }
        }

    @Test
    fun theWeeksGamesReleaseOnDaysAroundTheDevicesDateAndOnlySomeFallInTheWeek() =
        runTest(dispatcher) {
            val games = homeRepo.releasingThisWeek().successValue()
            val today =
                Clock.System
                    .now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
            val days = games.map { game -> checkNotNull(game.firstReleaseDate).utcDateOrNull()!!.let(today::daysUntil) }
            assertEquals(listOf(-1, 0, 0, 1, 2, 4, 6, 7), days)
            assertTrue(games.all { it.id != null }, "every game opens from its card")
            games.forEach { game -> detailsRepo.gameDetails(game.id ?: fail("Game without an ID")).successValue() }
        }

    @Test
    fun searchPagesThroughMatchingGamesThatOpen() =
        runTest(dispatcher) {
            val loaded = mutableListOf<SearchPage>()
            do {
                loaded += searchRepo.search("sample", page = loaded.size + 1).successValue()
            } while (!loaded.last().isLast)
            val games = loaded.flatMap { it.games }
            assertEquals(3, loaded.size, "several pages to scroll through")
            assertEquals(games.size, games.mapNotNull { it.id }.toSet().size)
            assertTrue(games.all { it.name.orEmpty().contains("Sample") && it.firstReleaseDate != null })
            games.forEach { game -> detailsRepo.gameDetails(game.id ?: fail("Result without an ID")).successValue() }

            val narrow = searchRepo.search("sample game ele", 1).successValue()
            assertEquals(listOf("Sample Game Eleven"), narrow.games.map { it.name })
            assertTrue(
                searchRepo
                    .search("no such game", 1)
                    .successValue()
                    .games
                    .isEmpty(),
            )
        }

    @Test
    fun everyListedGiveawayOpens() =
        runTest(dispatcher) {
            val giveaways = giveawaysRepo.giveaways(pageSize = ALL).successValue()
            assertTrue(giveaways.isNotEmpty())
            giveaways.forEach { giveaway ->
                val id = giveaway.id ?: fail("Giveaway without an ID")
                assertEquals(giveaway, giveawaysRepo.giveaway(id).successValue())
            }
        }

    @Test
    fun theChannelHasOneSampleVideoWithAWellFormedMadeUpId() =
        runTest(dispatcher) {
            val video = channelVideoRepo.latestVideo() ?: fail("No sample video")
            assertEquals("fxchannel01", video.id)
            assertTrue(video.title.isNotBlank())
        }

    @Test
    fun unknownItemsAreNotFound() =
        runTest(dispatcher) {
            assertEquals(DataError.NotFound, detailsRepo.gameDetails(UNKNOWN_ID).failureError())
            assertEquals(DataError.NotFound, giveawaysRepo.giveaway(UNKNOWN_ID).failureError())
            assertEquals(DataError.NotFound, detailsRepo.recommendations(UNKNOWN_ID).failureError())
        }

    @Test
    fun invalidRequestsAreRejected() =
        runTest(dispatcher) {
            suspend fun status(path: String) = client.get(path) { expectSuccess = false }.status
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/details"))
            assertEquals(
                HttpStatusCode.BadRequest,
                client
                    .get("v1/games/details") {
                        expectSuccess = false
                        parameter("id", "-1")
                    }.status,
            )
            assertEquals(HttpStatusCode.NotFound, status("v1/giveaways/abc"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/search?q=a&page=1&pageSize=20"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/search?q=doom&page=11&pageSize=20"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/trending?page=6"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/trending?page=0"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/anticipated?page=2&pageSize=21"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/anticipated?page=11&pageSize=20"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/all-time?page=6"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/all-time?page=0"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/all-time?pageSize=0"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/all-time?pageSize=51"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/all-time?page=3&pageSize=50"))
            assertEquals(HttpStatusCode.OK, status("v1/games/all-time?pageSize=20"))
            assertEquals(HttpStatusCode.OK, status("v1/games/all-time?page=2&pageSize=50"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/all-time?page=2&page=3"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/top-of-year?year=2025"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/games/this-week?page=1"))
            assertEquals(HttpStatusCode.BadRequest, status("v1/videos/latest?channel=other"))
            assertEquals(HttpStatusCode.NotFound, status("v1/unknown"))
            assertEquals(HttpStatusCode.MethodNotAllowed, client.post("v1/giveaways") { expectSuccess = false }.status)
        }

    @Test
    fun everyImageIsServedOffline() =
        runTest(dispatcher) {
            val imageClient = imageHttpClient(engine = createApiFixtureEngine(dispatcher))
            val imageUrls = (coverUrls() + screenshotUrls() + giveawayImageUrls()).distinct()
            assertTrue(imageUrls.isNotEmpty())
            imageUrls.forEach { url ->
                assertEquals(API_FIXTURES_HOST, Url(url).host, url)
                val response = imageClient.get(url)
                assertEquals(HttpStatusCode.OK, response.status, url)
                assertEquals(ContentType.Image.PNG, response.contentType())
                assertTrue(response.bodyAsBytes().take(PNG_SIGNATURE.size) == PNG_SIGNATURE, url)
            }
        }

    @Test
    fun sampleGamesCoverEveryGalleryState() =
        runTest(dispatcher) {
            val games = homeRepo.mostAnticipated(pageSize = ALL).successValue().mapNotNull { it.id }
            val galleries =
                (games + FIRST_GAME_ID).distinct().associateWith { id ->
                    val details = detailsRepo.gameDetails(id).successValue()
                    val gallery = mediaGallery(details.videos, details.screenshots)
                    // Every sample item is valid, so the gallery keeps all of them.
                    assertEquals(details.videos.orEmpty().size, gallery.videos.size, "videos of $id")
                    assertEquals(details.screenshots.orEmpty().size, gallery.screenshots.size, "screenshots of $id")
                    gallery
                }

            val large = checkNotNull(galleries[FIRST_GAME_ID])
            assertEquals(2, large.videos.size)
            assertEquals(12, large.screenshots.size)
            assertTrue(galleries.values.any { it.isEmpty }, "a game without media")
            assertTrue(galleries.values.any { it.videos.isEmpty() && it.screenshots.isNotEmpty() }, "screenshots only")
            assertTrue(galleries.values.any { it.videos.size == 1 && it.screenshots.isNotEmpty() }, "one video")
        }

    @Test
    fun otherHostsNeverReachTheNetwork() =
        runTest(dispatcher) {
            val imageClient = imageHttpClient(engine = createApiFixtureEngine(dispatcher))
            val realCover = "https://images.igdb.com/igdb/image/upload/t_720p/cover-101.webp"
            assertEquals(HttpStatusCode.NotFound, imageClient.get(realCover).status)
        }

    @Test
    fun externalLinksAreSafeAndPointAtTheReservedExampleDomain() =
        runTest(dispatcher) {
            val gameLinks =
                homeRepo.trendingNow().successValue().flatMap { game ->
                    detailsRepo
                        .gameDetails(game.id)
                        .successValue()
                        .websites
                        .orEmpty()
                        .mapNotNull { it.url }
                }
            val giveawayLinks =
                giveawaysRepo.giveaways(pageSize = ALL).successValue().flatMap { giveaway ->
                    listOfNotNull(giveaway.openGiveawayUrl, giveaway.gamerpowerUrl, giveaway.openGiveaway)
                }
            assertTrue(gameLinks.isNotEmpty() && giveawayLinks.isNotEmpty())
            (gameLinks + giveawayLinks).forEach { link ->
                assertEquals(link, link.toSafeExternalUrl())
                assertEquals("example.com", Url(link).host, link)
            }
        }

    // Covers as the app requests them: the card size, plus the smaller sizes it can substitute.
    private suspend fun coverUrls(): List<String> {
        val anticipated = homeRepo.mostAnticipated(pageSize = ALL).successValue().mapNotNull { it.cover?.url }
        val trending = homeRepo.trendingNow().successValue().mapNotNull { it.cover?.url }
        return (anticipated + trending).flatMap { url ->
            val cardUrl = url.toCoverUrl(CoverSize.P_720)
            listOf(cardUrl) +
                listOf(CoverSize.COVER_SMALL_2X, CoverSize.COVER_BIG).mapNotNull(cardUrl::largeCoverUrlAtOrNull)
        }
    }

    // Screenshots at every size the details screen requests: the gallery's thumbnail and previews, and the backdrop.
    private suspend fun screenshotUrls(): List<String> =
        detailsRepo
            .gameDetails(FIRST_GAME_ID)
            .successValue()
            .screenshots
            .orEmpty()
            .mapNotNull { it.url }
            .flatMap { url ->
                listOf(CoverSize.SCREENSHOT_MED, CoverSize.SCREENSHOT_BIG, CoverSize.P_720, CoverSize.P_1080)
                    .map { size -> "https:$url".toCoverUrl(size) }
            }

    private suspend fun giveawayImageUrls(): List<String> =
        giveawaysRepo.giveaways(pageSize = ALL).successValue().flatMap { listOfNotNull(it.image, it.thumbnail) }

    private fun <T> Outcome<T>.successValue(): T =
        when (this) {
            is Outcome.Success -> value
            is Outcome.Failure -> fail("Expected success, got $error")
        }

    private fun Outcome<*>.failureError(): DataError =
        when (this) {
            is Outcome.Success -> fail("Expected a failure, got $value")
            is Outcome.Failure -> error
        }

    private companion object {
        const val ALL = 1_000
        const val UNKNOWN_ID = 999_999

        // Sample Game One, the fixture game with a family.
        const val FIRST_GAME_ID = 101
        val PNG_SIGNATURE = listOf<Byte>(-119, 80, 78, 71, 13, 10, 26, 10)
    }
}
