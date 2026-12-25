// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import io.ktor.client.request.HttpRequestData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

private const val GAME_ID = 42
private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val TOKENS = """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"ann"}"""
private const val ME =
    """{"id":"ann","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
        """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""

/** What the page's visit counting gets from the shared code, through the real web graph and a mock backend. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WebAnalyticsTest : FacadeTest() {
    private val heard = mutableListOf<Pair<String, Map<String, String>>>()
    private var searchDelay = 0L
    private var saveDelay = 0L
    private var standing: String? = null

    private fun backend(request: HttpRequestData) =
        request.url.encodedPath.let { path ->
            when {
                path == "/v1/auth/password" || path == "/v1/auth/refresh" -> TOKENS
                path == "/v1/me" -> ME
                path == "/v1/me/sessions" || path == "/v1/me/passkeys" -> "[]"
                path == "/v1/games/search" -> """[{"id":1,"name":"Zelda"},{"id":2,"name":"Zelda 2"}]"""
                path == "/v1/me/games/$GAME_ID" -> state()
                path == "/v1/me/library/overview" ->
                    """{"collection":{"total":0,"playing":0,"completed":0,"backlog":0,"paused":0,"dropped":0},""" +
                        """"wishlist":0,"lists":[],""" +
                        """"limits":{"games":5000,"lists":50,"games_per_list":500,"list_games_total":5000}}"""
                path == "/v1/me/library/$GAME_ID" && request.method.value == "PATCH" -> {
                    standing = "playing"
                    """{"igdb_game_id":$GAME_ID,"status":"playing","removed":false,"version":1,""" +
                        """"added_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}"""
                }
                else -> "{}"
            }
        }

    private fun state() =
        """{"entry":${standing?.let {
            """{"status":"$it","added_at":"2026-12-01T00:00:00Z","version":1}"""
        } ?: "null"},""" +
            """"list_ids":[]}"""

    private fun page(browserReturn: BrowserAuthReturn? = null): BraindanceWeb =
        app(browserReturn = browserReturn) { request ->
            if (request.url.encodedPath == "/v1/games/search") delay(searchDelay)
            if (request.method.value == "PATCH") delay(saveDelay)
            val path = request.url.encodedPath
            if (path == "/v1/auth/logout") json("{}") else json(backend(request))
        }

    private fun BraindanceWeb.listen() =
        analytics.start { name, parameters -> heard += name to parameters.associate { it.name to it.value } }

    private fun TestScope.signIn(app: BraindanceWeb) {
        val screen = app.openSignIn(null).alsoDisposeLater { dispose() }
        screen.setEmail("ann@example.com")
        screen.continueWithEmail()
        screen.signIn("a password")
        advanceUntilIdle()
    }

    @Test
    fun nothingIsHeardBeforeStart() =
        runFacadeTest {
            val app = page()

            signIn(app)
            app.search.setText("zelda")
            app.search.submit()
            advanceUntilIdle()

            assertEquals(emptyList(), heard)
        }

    @Test
    fun anEmailSignInAfterStartIsOneLoginByEmail() =
        runFacadeTest {
            val app = page()
            app.listen()

            signIn(app)

            assertEquals(listOf("login" to mapOf("method" to "email")), heard)
        }

    @Test
    fun theReturnFromGoogleIsOneLoginByGoogle() =
        runFacadeTest {
            val app = page(BrowserAuthReturn.Completed)
            app.listen()

            app.openSignIn(null).alsoDisposeLater { dispose() }
            advanceUntilIdle()

            assertEquals(listOf("login" to mapOf("method" to "google")), heard)
        }

    @Test
    fun aSearchAndAnAddReachTheListenerWithoutTheWordsOrTheGame() =
        runFacadeTest {
            val app = page()
            app.listen()
            signIn(app)
            heard.clear()

            app.search.setText("zelda breath")
            app.search.submit()
            advanceUntilIdle()
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Playing)
            advanceUntilIdle()

            assertEquals(
                listOf("search" to mapOf("results" to "1-9"), "library_add" to mapOf("status" to "playing")),
                heard,
            )
            assertEquals(false, heard.toString().contains("zelda"))
            assertEquals(false, heard.toString().contains("$GAME_ID"))
        }

    @Test
    fun nothingAfterStopWhileARequestIsOnItsWay() =
        runFacadeTest {
            searchDelay = 5_000
            val app = page()
            app.listen()
            app.search.setText("zelda")
            app.search.submit()
            runCurrent()

            app.analytics.stop()
            advanceUntilIdle()

            assertEquals(emptyList(), heard, "the answer arrived into a closed gate")
        }

    @Test
    fun anEventThatHappenedWhileClosedIsNeverSentAfterTheGateOpensAgain() =
        runFacadeTest {
            val app = page()
            app.search.setText("zelda")
            app.search.submit()
            advanceUntilIdle()

            app.listen()
            advanceUntilIdle()

            assertEquals(emptyList(), heard)
        }

    @Test
    fun nothingFromTheOldAccountAfterAnotherAccountTookTheTabOver() =
        runFacadeTest {
            saveDelay = 5_000
            val app = page()
            app.listen()
            signIn(app)
            heard.clear()
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Playing)
            runCurrent()

            takeOver("bob")
            advanceUntilIdle()

            assertEquals(emptyList(), heard)
        }

    @Test
    fun theChoiceIsReadAndWrittenThroughTheSharedRulesOnTheClocksDay() =
        runFacadeTest {
            val clock =
                object : Clock {
                    var now = Instant.parse("2026-12-26T10:00:00Z")

                    override fun now() = now
                }
            val analytics = WebAnalytics(AnalyticsGate(), clock)
            val allowed = analytics.choiceToStore(true)
            val denied = analytics.choiceToStore(false)

            assertEquals("allow-2026-12-26-1", allowed)
            assertEquals("deny-2026-12-26-1", denied)
            assertEquals(true, analytics.isAllowed(allowed))
            assertEquals(false, analytics.isAllowed(denied))
            assertNull(analytics.isAllowed(null))
            assertEquals("2026-12-26", analytics.answeredOn(allowed))

            clock.now = Instant.parse("2027-06-26T00:00:00Z")
            assertNull(analytics.isAllowed(denied), "a no is asked again after six months")
            assertEquals(true, analytics.isAllowed(allowed), "a yes holds for twelve")
            clock.now = Instant.parse("2027-12-26T00:00:00Z")
            assertNull(analytics.isAllowed(allowed))
            assertNull(analytics.answeredOn(allowed))
        }

    @Test
    fun everyPageIsCountedUnderTheNameOfItsKindAndNeverWithAnIdOfAListOrAUsername() =
        runFacadeTest {
            val analytics = page().analytics

            for (kind in PageKind.entries) {
                val ref =
                    PageRef(
                        kind = kind,
                        id = 5.takeIf { kind in setOf(PageKind.Game, PageKind.Giveaway, PageKind.Event) },
                        listId = LIST_ID.takeIf { kind == PageKind.LibraryList },
                        handle = "secretname".takeIf { kind == PageKind.User },
                    )
                val counted = assertNotNull(analytics.page(ref), kind.name)
                assertEquals(kind.name, counted.name)
                assertEquals(false, counted.path.contains(LIST_ID), counted.path)
                assertEquals(false, counted.path.contains("secretname"), counted.path)
            }
            assertEquals("/lists/:id", analytics.page(PageRef(PageKind.LibraryList, null, listId = LIST_ID))?.path)
            assertEquals("/u/:handle", analytics.page(PageRef(PageKind.User, null, handle = "ann"))?.path)
            assertNull(analytics.page(PageRef(PageKind.Game, null)), "a game page without an ID has no address")
        }
}
