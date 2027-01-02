// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.loggedText
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** How the remote turns answers into values and failures, and what it sends. */
class LibraryRemoteTest {
    private val dispatcher = StandardTestDispatcher()
    private val requests = mutableListOf<HttpRequestData>()
    private var answer: (HttpRequestData) -> Triple<HttpStatusCode, String, Map<String, String>> =
        { _ -> Triple(HttpStatusCode.OK, "{}", emptyMap()) }
    private val remote =
        LibraryRemote(
            mockBackendClient(dispatcher) { request ->
                requests += request
                val (status, body, headers) = answer(request)
                respond(
                    body,
                    status,
                    headersOf(
                        HttpHeaders.ContentType to listOf("application/json"),
                        *headers.map { (name, value) -> name to listOf(value) }.toTypedArray(),
                    ),
                )
            },
        )

    private fun reply(
        status: HttpStatusCode,
        body: String = "{}",
        vararg headers: Pair<String, String>,
    ) {
        answer = { _ -> Triple(status, body, headers.toMap()) }
    }

    private fun error(code: String) = """{"error":{"code":"$code","message":"m","request_id":"r"}}"""

    private suspend fun failure(block: suspend () -> Unit): LibraryProblem =
        assertFailsWith<LibraryException> {
            block()
        }.problem

    @Test
    fun aMatchingEtagAnswersNotModifiedWithoutReadingABody() =
        runTest(dispatcher) {
            reply(HttpStatusCode.NotModified, "", HttpHeaders.ETag to "\"s5\"")
            val result = remote.overview(ifNoneMatch = "\"s5\"")
            assertEquals(Revalidated.NotModified("\"s5\""), result)
            assertEquals("\"s5\"", requests.single().headers[HttpHeaders.IfNoneMatch])
        }

    @Test
    fun aFreshAnswerCarriesItsEtag() =
        runTest(dispatcher) {
            reply(
                HttpStatusCode.OK,
                """{"items":[{"igdb_game_id":7,"status":"mystery","added_at":"2026-12-01T00:00:00Z","version":1,"game":null}],
                    "total":1,"next_cursor":null}""",
                HttpHeaders.ETag to "\"s6\"",
            )
            val page = assertIs<Revalidated.Fresh<ShelfPage>>(remote.shelf(Shelf.Wishlist, order = ShelfOrder.Release))
            assertEquals("\"s6\"", page.etag)
            val item = page.value.items.single()
            assertEquals("mystery", item.status, "a status from a newer API decodes")
            assertNull(LibraryStatus.fromApiName(item.status), "and maps to no known status")
            assertNull(item.game)
            assertEquals("shelf=wishlist&sort=release", requests.single().url.encodedQuery)
        }

    @Test
    fun theShelfSendsOnlyTheArgumentsItIsGiven() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, """{"items":[],"total":0,"next_cursor":null}""")
            remote.shelf(Shelf.Collection, LibraryStatus.Paused, ShelfOrder.Name, "100% a_b", "c1", 20)
            assertEquals(
                "shelf=collection&status=paused&sort=name&q=100%25+a_b&cursor=c1&limit=20",
                requests
                    .single()
                    .url.encodedQuery
                    .replace("%20", "+"),
            )
        }

    @Test
    fun aWriteSendsItsPreconditionsAndNullClearsAField() =
        runTest(dispatcher) {
            reply(
                HttpStatusCode.Created,
                """{"igdb_game_id":7,"status":"playing","removed":false,"version":1,"added_at":"a","updated_at":"u"}""",
            )
            val saved =
                remote.save(
                    7,
                    LibraryEntryChange(status = JsonPrimitive("playing"), notes = JsonNull),
                    ifMatch = 3,
                    createOnly = true,
                )
            assertTrue(saved.created)
            assertEquals(7, saved.entry.igdbGameId)
            val request = requests.single()
            assertEquals(HttpMethod.Patch, request.method)
            assertEquals("\"3\"", request.headers[HttpHeaders.IfMatch])
            assertEquals("*", request.headers[HttpHeaders.IfNoneMatch])
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(
                JsonObject(mapOf("status" to JsonPrimitive("playing"), "notes" to JsonNull)),
                body,
                "left out means kept",
            )
        }

    @Test
    fun everyDocumentedFailureBecomesItsOwnProblem() =
        runTest(dispatcher) {
            suspend fun problem(
                status: HttpStatusCode,
                code: String? = null,
                vararg headers: Pair<String, String>,
            ): LibraryProblem {
                reply(status, code?.let(::error) ?: "not json", *headers)
                return failure { remote.addToList("0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c11", 1).let { } }
            }
            assertEquals(LibraryProblem.SessionEnded, problem(HttpStatusCode.Unauthorized, "unauthorized"))
            assertEquals(LibraryProblem.NotFound("game_not_found"), problem(HttpStatusCode.NotFound, "game_not_found"))
            assertEquals(LibraryProblem.NotFound("list_not_found"), problem(HttpStatusCode.NotFound, "list_not_found"))
            assertEquals(LibraryProblem.Conflict("list_full"), problem(HttpStatusCode.Conflict, "list_full"))
            assertEquals(LibraryProblem.Conflict("library_full"), problem(HttpStatusCode.Conflict, "library_full"))
            assertEquals(
                LibraryProblem.PreconditionFailed("\"4\""),
                problem(
                    HttpStatusCode.PreconditionFailed,
                    "precondition_failed",
                    HttpHeaders.ETag to "\"4\"",
                ),
            )
            assertEquals(LibraryProblem.CursorExpired, problem(HttpStatusCode.Gone, "cursor_expired"))
            assertEquals(LibraryProblem.Unknown(410, "something_else"), problem(HttpStatusCode.Gone, "something_else"))
            assertEquals(
                LibraryProblem.Invalid(400, "invalid_name"),
                problem(HttpStatusCode.BadRequest, "invalid_name"),
            )
            assertEquals(
                LibraryProblem.Invalid(413, "payload_too_large"),
                problem(HttpStatusCode.PayloadTooLarge, "payload_too_large"),
            )
            assertEquals(
                LibraryProblem.Invalid(415, "unsupported_media_type"),
                problem(HttpStatusCode.UnsupportedMediaType, "unsupported_media_type"),
            )
            assertEquals(LibraryProblem.Invalid(400, null), problem(HttpStatusCode.BadRequest))
            assertEquals(
                LibraryProblem.RateLimited(7.seconds, "rate_limited"),
                problem(
                    HttpStatusCode.TooManyRequests,
                    "rate_limited",
                    HttpHeaders.RetryAfter to "7",
                ),
            )
            assertEquals(LibraryProblem.RateLimited(null), problem(HttpStatusCode.TooManyRequests))
            assertEquals(
                LibraryProblem.RateLimited(80_000.seconds, "import_daily_limit"),
                problem(HttpStatusCode.TooManyRequests, "import_daily_limit", HttpHeaders.RetryAfter to "80000"),
            )
            assertEquals(
                LibraryProblem.Unavailable("games_unavailable", 5.seconds),
                problem(HttpStatusCode.ServiceUnavailable, "games_unavailable", HttpHeaders.RetryAfter to "5"),
            )
            assertEquals(LibraryProblem.Unknown(500, null), problem(HttpStatusCode.InternalServerError))
        }

    @Test
    fun anAnswerThatIsNotTheContractsShapeIsUnknownNotACrash() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, """{"entries":"nope"}""")
            assertEquals(LibraryProblem.Unknown(200, null), failure { remote.changes() })
        }

    @Test
    fun aDeletedListArrivesAsATombstoneWithoutNameOrDescription() =
        runTest(dispatcher) {
            val tombstone =
                """{"id":"$TOMBSTONE_ID","name":null,"description":null,"game_count":0,"deleted":true,"version":4,
                    "created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-02T00:00:00Z"}"""
            val live =
                """{"id":"$LIVE_ID","name":"Co-op nights","description":null,"game_count":2,"deleted":false,"version":1,
                    "created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}"""
            reply(
                HttpStatusCode.OK,
                """{"entries":[],"lists":[$live,$tombstone],"list_items":[],"games":[],
                    "cursor":"MS4xLmFhYWFhYWFhYWFhYQ","has_more":false}""",
            )
            val page = remote.changes(cursor = "MS4xLmFhYWFhYWFhYWFhYQ")
            assertEquals(listOf(LIVE_ID, TOMBSTONE_ID), page.lists.map { it.id })
            assertEquals("Co-op nights", page.lists.first().name)
            val deleted = page.lists.last()
            assertTrue(deleted.deleted)
            assertNull(deleted.name, "a tombstone has no name")
            assertNull(deleted.description)
            assertEquals(0, deleted.gameCount)

            reply(
                HttpStatusCode.OK,
                """{"results":[
                    {"kind":"list","id":"$TOMBSTONE_ID","outcome":"applied","list":$tombstone},
                    {"kind":"list","id":"$TOMBSTONE_ID","outcome":"rejected","error":"list_deleted",
                    "list":$tombstone}]}""",
            )
            val results =
                remote
                    .sync(
                        listOf(
                            SyncChange(
                                kind = "list",
                                id = TOMBSTONE_ID,
                                modifiedAt = "2026-12-02T00:00:00Z",
                                removed = true,
                            ),
                        ),
                    ).results
            assertEquals(listOf("applied", "rejected"), results.map { it.outcome })
            assertEquals("list_deleted", results.last().error)
            assertTrue(results.all { it.list?.deleted == true && it.list?.name == null })
        }

    @Test
    fun aLostConnectionIsNetwork() =
        runTest(dispatcher) {
            val offline =
                LibraryRemote(mockBackendClient(dispatcher) { throw IOException("offline") })
            assertEquals(LibraryProblem.Network, failure { offline.overview().let { } })
        }

    @Test
    fun anImportBatchGetsThirtySecondsAndIsSentOnce() =
        runTest(dispatcher) {
            var answerAfter = 25.seconds
            var status = HttpStatusCode.OK
            val slow =
                LibraryRemote(
                    mockBackendClient(dispatcher) { request ->
                        requests += request
                        delay(answerAfter)
                        respondJson(IMPORT_ANSWER, status)
                    },
                )
            val batch = ImportRequest("id", "2026-12-29T10:00:00Z", "picks", "fill", listOf(ImportRow(7, "playing")))

            assertEquals(1, slow.saveImport(batch).record.added)

            answerAfter = 31.seconds
            assertEquals(LibraryProblem.Network, failure { slow.saveImport(batch) })

            answerAfter = 0.seconds
            status = HttpStatusCode.ServiceUnavailable
            assertIs<LibraryProblem.Unavailable>(failure { slow.saveImport(batch) })
            assertEquals(3, requests.size, "one request for each call")
        }

    @Test
    fun gameIdsAndListIdsAreCheckedBeforeTheyReachAPath() =
        runTest(dispatcher) {
            reply(HttpStatusCode.NoContent, "")
            assertFailsWith<IllegalArgumentException> { remote.remove(0) }
            assertFailsWith<IllegalArgumentException> { remote.removeFromList("../x", 1) }
            assertFailsWith<IllegalArgumentException> { remote.deleteList("") }
            assertEquals(emptyList(), requests.map { it.url })
        }

    private companion object {
        const val LIVE_ID = "0c2a1d2e-5b1e-4d6f-9a31-6a2f2f6f5c11"
        const val IMPORT_ANSWER =
            """{"import":{"id":"id","source":"picks","created_at":"2026-12-29T10:00:00Z","added":1,"moved":0,
                "updated":0},"results":[{"igdb_game_id":7,"result":"added","status":"playing"}]}"""
        const val TOMBSTONE_ID = "5d3b2e1f-6c2f-4e70-8b42-7b3a3a7a6d22"
    }

    @Test
    fun anUnreadableAnswerIsLoggedWithoutItsText() =
        runTest(dispatcher) {
            reply(HttpStatusCode.OK, """{"notes":"my secret note" cut""")

            val logged = loggedText { failure { remote.entry(7) } }

            assertTrue(logged.isNotEmpty())
            assertEquals(emptyList(), logged.filter { "secret" in it })
        }
}
