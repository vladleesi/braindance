// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.auth.AccessTokenSource
import dev.vladleesi.braindanceapp.data.auth.CredentialPolicy
import dev.vladleesi.braindanceapp.data.config.ApiConfig.AuthEndpoints
import dev.vladleesi.braindanceapp.data.config.ApiConfig.ProfileEndpoints
import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * What the profile routes send and what they make of the backend's recorded answers: the public reads carry nothing
 * that says who asks, every page of one read uses one size, and each failure is the problem a screen can act on.
 */
class ProfileRepositoryTest {
    private val dispatcher = StandardTestDispatcher()
    private val requests = mutableListOf<HttpRequestData>()
    private var cookiesAllowedFor = mutableListOf<String>()
    private var answer: (HttpRequestData) -> Pair<HttpStatusCode, String> = { _ -> HttpStatusCode.OK to "{}" }
    private var retryAfter: String? = null
    private val known = KnownGames()
    private val repository =
        ProfileRepository(
            ProfileRemote(
                mockBackendClient(
                    dispatcher,
                    auth = {
                        tokens =
                            {
                                object : AccessTokenSource {
                                    override suspend fun accessToken() = "secret-token"

                                    override suspend fun refreshAfterRejection(rejected: String): String? = null
                                }
                            }
                        credentials = CredentialPolicy { cookiesAllowedFor += url.build().encodedPath }
                    },
                ) { request ->
                    requests += request
                    val (status, body) = answer(request)
                    respond(
                        body,
                        status,
                        headersOf(
                            HttpHeaders.ContentType to listOf("application/json"),
                            *listOfNotNull(retryAfter?.let { HttpHeaders.RetryAfter to listOf(it) }).toTypedArray(),
                        ),
                    )
                },
            ),
            known,
        )

    private fun reply(
        status: HttpStatusCode,
        body: String,
    ) {
        answer = { _ -> status to body }
    }

    private fun HttpRequestData.query(name: String): String? = url.parameters[name]

    @Test
    fun everyPublicReadGoesOutWithNoTokenNoCookiesAndNoCsrfHeader() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.OVERVIEW)
            repository.overview("ann_plays")
            reply(HttpStatusCode.OK, ProfileSamples.GAMES_PAGE_ONE)
            repository.games("ann_plays", null, LibrarySort.Added, null)
            reply(HttpStatusCode.OK, ProfileSamples.WISHLIST)
            repository.wishlist("ann_plays", LibrarySort.Release, null)
            reply(HttpStatusCode.OK, ProfileSamples.LISTS)
            repository.lists("ann_plays", null)
            reply(HttpStatusCode.OK, ProfileSamples.LIST)
            repository.list("ann_plays", "023d5693-5992-432a-9e19-5ad39c7a76fc", LibrarySort.Added, null)

            assertEquals(5, requests.size)
            for (request in requests) {
                assertFalse(request.headers.contains(HttpHeaders.Authorization), request.url.toString())
                assertFalse(request.headers.contains("X-Requested-With"), request.url.toString())
                assertTrue(request.url.encodedPath.startsWith("/v1/profiles/"))
            }
            assertEquals(emptyList(), cookiesAllowedFor, "the browser never sends credentials to a public route")
        }

    @Test
    fun theOwnProfileRoutesCarryTheTokenAndNothingElseOfTheAuthRoutes() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.OWN)
            repository.mine()
            repository.change(isPublic = true)

            assertEquals(listOf("/v1/me/profile", "/v1/me/profile"), requests.map { it.url.encodedPath })
            assertTrue(requests.all { it.headers[HttpHeaders.Authorization] == "Bearer secret-token" })
            assertEquals(emptyList(), cookiesAllowedFor)
        }

    @Test
    fun theAddressesOfPublicRoutesAreNotAccountRoutes() {
        val handle = "ann_plays"
        for (
        path in
        listOf(
            ProfileEndpoints.profile(handle),
            ProfileEndpoints.games(handle),
            ProfileEndpoints.list(handle, "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"),
        )
        ) {
            assertFalse(AuthEndpoints.needsAccessToken(path), path)
            assertFalse(AuthEndpoints.usesAuthCookies(path), path)
        }
        assertTrue(
            AuthEndpoints
                .needsAccessToken(ProfileEndpoints.MINE),
        )
    }

    @Test
    fun aHandleOrListIdThatWouldChangeThePathIsRefusedBeforeAnyRequest() =
        runTest(dispatcher) {
            for (handle in listOf("a", "ann/plays", "ann plays", "ann?x=1", "../me", "a".repeat(31), "")) {
                assertFailsWithIllegalArgument { repository.overview(handle) }
            }
            assertFailsWithIllegalArgument { repository.list("ann_plays", "../x", LibrarySort.Added, null) }
            assertEquals(0, requests.size)
        }

    private suspend fun assertFailsWithIllegalArgument(block: suspend () -> Unit) {
        val failed =
            try {
                block()
                false
            } catch (_: IllegalArgumentException) {
                true
            }
        assertTrue(failed)
    }

    @Test
    fun theOverviewOfARecordedProfileIsReadInFull() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.OVERVIEW)
            val overview = assertIs<ProfileResult.Done<ProfileOverview>>(repository.overview("ann_plays")).value

            assertEquals("Ann_Plays", overview.header.handle)
            assertEquals("Ann", overview.header.name)
            assertEquals("December 2026", overview.header.joined)
            assertEquals("RPGs mostly.\nSlow games too.", overview.header.bio)
            assertEquals(6, overview.games?.counts?.total)
            assertEquals(listOf(2L, 1L), overview.games?.playing?.map { it.gameId })
            assertNull(
                overview.games
                    ?.playing
                    ?.first()
                    ?.status,
                "a rail carries no status",
            )
            assertEquals(2, overview.wishlist?.count)
            assertEquals(1, overview.listCount)
            val list = overview.lists.single()
            assertEquals("Cozy games", list.name)
            assertEquals(LocalDate(2026, 12, 2), list.updatedOn)
            assertEquals(2, list.coverUrls.size)
        }

    @Test
    fun everyGameAProfileShowsIsKnownToItsPage() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.OVERVIEW)
            repository.overview("ann_plays")
            assertEquals("Game 1", known[1]?.name)
            assertEquals("https://images.igdb.com/igdb/image/upload/t_720p/co1.webp", known[1]?.coverUrl)
            assertEquals(listOf("Game 3", "Game 8"), listOf(known[3]?.name, known[8]?.name))
            reply(HttpStatusCode.OK, ProfileSamples.GAMES_PAGE_ONE)
            repository.games("ann_plays", null, LibrarySort.Added, null)
            assertEquals("Game 6", known[6]?.name)

            for ((body, read) in listOf<Pair<String, suspend () -> Unit>>(
                ProfileSamples.WISHLIST to { repository.wishlist("ann_plays", LibrarySort.Added, null) },
                ProfileSamples.LIST.replace("\"igdb_game_id\":1,", "\"igdb_game_id\":7,") to
                    { repository.list("ann_plays", LIST_ID, LibrarySort.Added, null) },
            )) {
                known.remember(7L, "Before", null)
                reply(HttpStatusCode.OK, body)
                read()
                assertTrue(known[7]?.name != "Before", "read again")
            }
        }

    @Test
    fun aProfileWithNoDisplayNameShowsItsHandle() =
        runTest(dispatcher) {
            reply(
                HttpStatusCode.OK,
                ProfileSamples.OVERVIEW.replace("\"display_name\":\"Ann\"", "\"display_name\":null"),
            )
            val overview = assertIs<ProfileResult.Done<ProfileOverview>>(repository.overview("ann_plays")).value
            assertEquals("Ann_Plays", overview.header.name)
        }

    @Test
    fun partsTheOwnerKeepsOffAreLeftOutOfTheOverview() =
        runTest(dispatcher) {
            val bare =
                """{"handle":"Quiet","display_name":null,"bio":null,"joined":"2026-03",""" +
                    """"lists":{"count":0,"items":[]}}"""
            reply(HttpStatusCode.OK, bare)
            val overview = assertIs<ProfileResult.Done<ProfileOverview>>(repository.overview("quiet_one")).value
            assertNull(overview.games)
            assertNull(overview.wishlist)
            assertEquals(0, overview.listCount)
            assertEquals("March 2026", overview.header.joined)
        }

    @Test
    fun aGamesPageAsksForOneStatusSortAndSizeAndGivesItsCursorBack() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.GAMES_PAGE_ONE)
            val first =
                assertIs<ProfileResult.Done<*>>(
                    repository.games("ann_plays", LibraryStatus.Playing, LibrarySort.Name, null),
                )
            val page = assertNotNull(first.value as? LibraryPage<*>)
            assertEquals(6, page.total)
            val cursor = assertNotNull(page.nextCursor)

            reply(HttpStatusCode.OK, ProfileSamples.GAMES_PAGE_TWO)
            repository.games("ann_plays", LibraryStatus.Playing, LibrarySort.Name, cursor)

            val (one, two) = requests
            assertEquals("playing", one.query("status"))
            assertEquals("name", one.query("sort"))
            assertEquals(ProfileRepository.PAGE_SIZE.toString(), one.query("limit"))
            assertNull(one.query("cursor"))
            assertEquals(cursor, two.query("cursor"))
            // The cursor is bound to the limit, status, and sort of the first page, so each later page repeats them.
            assertEquals(
                listOf("playing", "name", one.query("limit")),
                listOf(two.query("status"), two.query("sort"), two.query("limit")),
            )
        }

    @Test
    fun aListsGamesAreInTheOrderTheyWereAddedToItUnlessAnotherSortIsAsked() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.LIST)
            val result =
                assertIs<ProfileResult.Done<ProfileListResult>>(
                    repository.list("ann_plays", "023d5693-5992-432a-9e19-5ad39c7a76fc", LibrarySort.Added, null),
                ).value
            assertEquals("list", requests.single().query("sort"))
            assertEquals("Cozy games", result.list?.name)
            assertEquals(listOf(1L, 3L), result.page.items.map { it.gameId })

            requests.clear()
            repository.list("ann_plays", "023d5693-5992-432a-9e19-5ad39c7a76fc", LibrarySort.Release, null)
            assertEquals("release", requests.single().query("sort"))
        }

    private suspend fun listWithShortId(shortId: String?): ProfileList? {
        val field = shortId?.let { ",\"short_id\":$it" }.orEmpty()
        val day = "\"updated_on\":\"2026-12-02\""
        reply(HttpStatusCode.OK, ProfileSamples.LIST.replace(day, "$day$field"))
        return assertIs<ProfileResult.Done<ProfileListResult>>(
            repository.list("ann_plays", LIST_ID.take(8), LibrarySort.Added, null),
        ).value.list
    }

    @Test
    fun aListsOwnPageGivesItsShortIdWhenTheAnswerNamesTheStartOfItsId() =
        runTest(dispatcher) {
            val list = assertNotNull(listWithShortId("\"${LIST_ID.take(8)}\""))
            assertEquals(LIST_ID, list.id)
            assertEquals(LIST_ID.take(8), list.shortId)
            assertEquals(LIST_ID.take(8), list.linkId)
            // The address asked for is whatever the player opened, here the first 8 characters.
            assertTrue(
                requests
                    .single()
                    .url.encodedPath
                    .endsWith("/lists/${LIST_ID.take(8)}"),
            )
        }

    @Test
    fun aShortIdThatIsMissingNullOrNotTheStartOfTheIdIsNeverBelieved() =
        runTest(dispatcher) {
            val unreliable =
                listOf(
                    null,
                    "null",
                    "\"\"",
                    "\"zzzzzzzz\"",
                    "\"${LIST_ID.take(7)}\"",
                    "\"${LIST_ID.take(9)}\"",
                    "\"${LIST_ID.take(8).uppercase()}\"",
                    "\"${LIST_ID}\"",
                    "\"ffffffff\"",
                    "\" ${LIST_ID.take(7)}\"",
                )
            for (shortId in unreliable) {
                val list = assertNotNull(listWithShortId(shortId), "$shortId")
                assertNull(list.shortId, "$shortId")
                assertEquals(LIST_ID, list.linkId, "$shortId: the whole ID the answer names")
            }
        }

    @Test
    fun aListsAddressInACardNeverHasAShortId() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.LISTS)
            val page = assertIs<ProfileResult.Done<LibraryPage<ProfileList>>>(repository.lists("ann_plays", null)).value
            assertNull(page.items.single().shortId)
        }

    @Test
    fun everyNotAvailableReasonIsTheSameProblem() =
        runTest(dispatcher) {
            reply(HttpStatusCode.NotFound, ProfileSamples.NOT_AVAILABLE)
            assertEquals(ProfileResult.Failed(ProfileProblem.NotAvailable), repository.overview("nobody_here"))
            // A 404 with any other body, or none, is the same page that is not available.
            reply(HttpStatusCode.NotFound, "")
            assertEquals(
                ProfileResult.Failed(ProfileProblem.NotAvailable),
                repository.wishlist("nobody_here", LibrarySort.Added, null),
            )
            reply(HttpStatusCode.NotFound, """{"error":{"code":"list_not_found","message":"m","request_id":"r"}}""")
            assertEquals(
                ProfileResult.Failed(ProfileProblem.NotAvailable),
                repository.list("nobody_here", "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b", LibrarySort.Added, null),
            )
        }

    @Test
    fun aRateLimitCarriesHowLongToWaitAndIsNotAPrivateProfile() =
        runTest(dispatcher) {
            retryAfter = "30"
            reply(
                HttpStatusCode.TooManyRequests,
                """{"error":{"code":"rate_limited","message":"m","request_id":"r"}}""",
            )
            assertEquals(ProfileResult.Failed(ProfileProblem.RateLimited(30.seconds)), repository.overview("ann_plays"))
            retryAfter = null
            assertEquals(ProfileResult.Failed(ProfileProblem.RateLimited(null)), repository.overview("ann_plays"))
        }

    @Test
    fun aBusyDatabaseAndAGatewayErrorAreUnavailableAndAnythingElseIsUnknown() =
        runTest(dispatcher) {
            retryAfter = "2"
            reply(
                HttpStatusCode.ServiceUnavailable,
                """{"error":{"code":"library_busy","message":"m","request_id":"r"}}""",
            )
            assertEquals(ProfileResult.Failed(ProfileProblem.Unavailable(2.seconds)), repository.overview("ann_plays"))
            retryAfter = null
            reply(HttpStatusCode.BadGateway, "")
            assertIs<ProfileResult.Failed>(repository.overview("ann_plays")).also {
                assertIs<ProfileProblem.Unavailable>(it.problem)
            }
            reply(HttpStatusCode.InternalServerError, "")
            assertEquals(ProfileResult.Failed(ProfileProblem.Unknown(500, null)), repository.overview("ann_plays"))
            reply(HttpStatusCode.OK, "not json")
            assertEquals(ProfileResult.Failed(ProfileProblem.Unknown(200, null)), repository.overview("ann_plays"))
        }

    @Test
    fun anOwnWriteSendsOnlyTheFieldsThatChangedAndClearsWithNull() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.OWN)
            repository.change(isPublic = true)
            repository.change(displayName = "", bio = "")
            repository.change(handle = "New_Name", displayName = "Ann", showsGames = false, showsWishlist = true)

            val bodies = requests.map { (it.body as TextContent).text }
            assertEquals("""{"public_profile":true}""", bodies[0])
            assertEquals("""{"display_name":null,"bio":null}""", bodies[1])
            assertEquals(
                """{"handle":"New_Name","display_name":"Ann","show_games":false,"show_wishlist":true}""",
                bodies[2],
            )
            assertTrue(requests.all { it.method == HttpMethod.Patch })
        }

    @Test
    fun anOwnProfileIsReadAndAnEmptyOneHasNoHandleAndEverythingOff() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, ProfileSamples.OWN)
            val own = assertIs<ProfileResult.Done<OwnProfile>>(repository.mine()).value
            assertEquals(OwnProfile("Ann_Plays", "Ann", "RPGs mostly.\nSlow games too.", true, true, true, false), own)

            reply(HttpStatusCode.OK, ProfileSamples.OWN_EMPTY)
            assertEquals(
                OwnProfile(
                    null,
                    null,
                    null,
                    isPublic = false,
                    showsGames = false,
                    showsWishlist = false,
                    isHidden = false,
                ),
                assertIs<ProfileResult.Done<OwnProfile>>(repository.mine()).value,
            )
        }

    @Test
    fun theRefusalsOfAWriteAreTheProblemsAScreenActsOn() =
        runTest(dispatcher) {
            reply(HttpStatusCode.BadRequest, ProfileSamples.HANDLE_REQUIRED)
            assertEquals(ProfileResult.Failed(ProfileProblem.HandleRequired), repository.change(isPublic = true))
            reply(HttpStatusCode.Conflict, ProfileSamples.HANDLE_TAKEN)
            assertEquals(ProfileResult.Failed(ProfileProblem.HandleTaken), repository.change(handle = "taken_one"))
            reply(HttpStatusCode.BadRequest, ProfileSamples.INVALID_BIO)
            assertEquals(ProfileResult.Failed(ProfileProblem.Invalid("invalid_bio")), repository.change(bio = "x"))
            reply(HttpStatusCode.Forbidden, """{"error":{"code":"profile_hidden","message":"m","request_id":"r"}}""")
            assertEquals(ProfileResult.Failed(ProfileProblem.ProfileHidden), repository.change(isPublic = true))
            reply(HttpStatusCode.Unauthorized, """{"error":{"code":"unauthorized","message":"m","request_id":"r"}}""")
            assertEquals(ProfileResult.Failed(ProfileProblem.SessionEnded), repository.mine())
        }

    @Test
    fun aWriteThatCannotBeSentIsNetwork() =
        runTest(dispatcher) {
            val offline =
                ProfileRepository(ProfileRemote(mockBackendClient(dispatcher) { throw IOException("offline") }))
            assertEquals(ProfileResult.Failed(ProfileProblem.Network), offline.change(isPublic = true))
            assertEquals(ProfileResult.Failed(ProfileProblem.Network), offline.overview("ann_plays"))
        }

    @Test
    fun theTextRulesRefuseWhatTheBackendRefuses() {
        assertEquals("ann_plays", ProfileRules.cleanHandle("  ann_plays "))
        for (handle in listOf("ab", "a".repeat(31), "ann-plays", "ann plays", "ånn_plays", "ann.plays", "")) {
            assertNull(ProfileRules.cleanHandle(handle), handle)
        }
        assertEquals("", ProfileRules.cleanDisplayName("   "))
        assertEquals("a".repeat(40), ProfileRules.cleanDisplayName("a".repeat(40)))
        assertNull(ProfileRules.cleanDisplayName("a".repeat(41)))
        for (name in listOf(
            "a\nb",
            "a\u0000b",
            "a\u202Eb",
            "a\u2066b",
            "a\u200Bb",
            "a\u2060b",
            "a\uFEFFb",
            "a\u2028b",
            "a\u2029b",
            "a\u00ADb",
            "a\u180Eb",
            "a\u115Fb",
            "a\u1160b",
            "a\u3164b",
            "a\uFFA0b",
            "a\u200Eb",
            "a\u200Fb",
            "a\u061Cb",
            "a\uD800b",
            "a\uDC00b",
            "a\uD83Dz",
            "a\u2800b",
            "a\u034Fb",
            "a\uFE00b",
            "a\uFE0Fb",
            "a\uDB40\uDC01b",
        )) {
            assertNull(ProfileRules.cleanDisplayName(name), name.map { it.code.toString(16) }.toString())
            assertNull(ProfileRules.cleanBio(name.replace("\n", "\u0007")), "a bio refuses it too")
        }
        assertEquals("one\ntwo", ProfileRules.cleanBio("one\r\ntwo"))
        assertEquals("one\n\ntwo", ProfileRules.cleanBio("one\n\n\n\n\ntwo"), "three or more breaks become two")
        assertEquals("\uD83D\uDE00 ok", ProfileRules.cleanDisplayName("\uD83D\uDE00 ok"), "a pair is a character")
        assertEquals("a".repeat(160), ProfileRules.cleanBio("a".repeat(160)))
        assertNull(ProfileRules.cleanBio("a".repeat(161)))
    }

    @Test
    fun saveHasSomethingToSendOnlyWhenAValueDiffersAfterTrimming() {
        val saved = OwnProfile("ann_plays", "Ann", "Bio", true, false, false, false)
        assertFalse(ProfileRules.isChanged(saved, " Ann ", "ann_plays", "Bio\r\n".trim()))
        assertTrue(ProfileRules.isChanged(saved, "Ann", "ann_plays", "Bio!"))
        assertTrue(ProfileRules.isChanged(saved, "Ann", "Ann_Plays", "Bio"))
        assertFalse(ProfileRules.isChanged(OwnProfile(null, null, null, false, false, false, false), "", "", ""))
        val spaced = OwnProfile("ann_plays", "Ann", "one\n\ntwo", true, false, false, false)
        assertFalse(
            ProfileRules.isChanged(spaced, "Ann", "ann_plays", "one\n\n\n\ntwo"),
            "the backend stores two breaks",
        )
    }
}

private const val LIST_ID = "023d5693-5992-432a-9e19-5ad39c7a76fc"
