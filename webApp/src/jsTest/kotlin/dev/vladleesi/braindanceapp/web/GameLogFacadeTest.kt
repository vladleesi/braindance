// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val GAME_ID = 42

private const val DETAILS =
    """{"id":$GAME_ID,"name":"Zelda","kind":"game","platforms":[{"id":130,"name":"Nintendo Switch"},""" +
        """{"id":6,"name":"PC (Microsoft Windows)"}],"time_to_beat":{"hastily":64800,"count":3},""" +
        """"family":{"variants":[{"id":43,"name":"Zelda: Master Edition","label":"Master Edition",""" +
        """"kind":"edition"}]}}"""

private const val ENTRY =
    """{"igdb_game_id":$GAME_ID,"status":"playing","rating":"like","hours":12.5,"platform_id":130,""" +
        """"removed":false,"version":3,"added_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}"""

/** An edition's page whose answer names its game but not the game's family. */
private const val EDITION =
    """{"id":43,"name":"Zelda: Master Edition","kind":"edition","canonical_id":$GAME_ID,""" +
        """"canonical":{"id":$GAME_ID,"name":"Zelda","kind":"game"}}"""

/** The log of a game as the web app sees it: the line, the editor's fields, and what a save sends. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class GameLogFacadeTest : FacadeTest() {
    private val patches = mutableListOf<HttpRequestData>()

    /** Takes over the requests for the entry, to script what a test needs. */
    private var entry: (MockRequestHandleScope.(HttpRequestData) -> HttpResponseData)? = null

    /** The game whose details the server cannot answer. */
    private var failingId: String? = null

    private fun backendApp(): BraindanceWeb =
        app { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/auth/password" ->
                    json("""{"access_token":"a","expires_in":900,"session_id":"s","user_id":"ann"}""")
                path == "/v1/me" ->
                    json(
                        """{"id":"ann","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                            """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}""",
                    )
                path == "/v1/games/details" && request.url.parameters["id"] == failingId -> failure()
                path == "/v1/games/details" ->
                    json(if (request.url.parameters["id"] == "43") "[$EDITION]" else "[$DETAILS]")
                path == "/v1/me/games/43" ->
                    json(
                        """{"entry":{"status":"playing","added_at":"2026-12-01T00:00:00Z","version":3},""" +
                            """"list_ids":[]}""",
                    )
                path == "/v1/me/library/43" -> {
                    if (request.method.value == "PATCH") patches += request
                    json(ENTRY.replace(""""igdb_game_id":$GAME_ID""", """"igdb_game_id":43"""))
                }
                path == "/v1/me/games/$GAME_ID" ->
                    json(
                        """{"entry":{"status":"playing","added_at":"2026-12-01T00:00:00Z","version":3,""" +
                            """"rating":"like","hours":12.5,"platform_id":130},"list_ids":[]}""",
                    )
                path == "/v1/me/library/$GAME_ID" -> {
                    if (request.method.value == "PATCH") patches += request
                    entry?.invoke(this, request) ?: json(ENTRY)
                }
                else -> json("[]")
            }
        }

    private fun TestScope.signedInGame(): GameScreen {
        val app = backendApp()
        val signIn = app.openSignIn(null).alsoDisposeLater { dispose() }
        signIn.setEmail("ann@example.com")
        signIn.continueWithEmail()
        signIn.signIn("a password")
        advanceUntilIdle()
        val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
        advanceUntilIdle()
        return game
    }

    @Test
    fun theLineAndTheEditorShowTheEntryByTheSharedNames() =
        runFacadeTest {
            val log = signedInGame().log
            val line = log.line.get()
            assertEquals("Liked", line?.verdict)
            assertEquals("12.5", line?.hours)
            assertNull(line?.platform)

            log.open()
            advanceUntilIdle()

            val view = log.state.get()
            assertEquals("Open", view.kind)
            assertEquals("Zelda", view.name)
            val form = checkNotNull(view.form)
            assertEquals("Liked", form.verdict)
            assertEquals("playing", form.status)
            assertEquals("12.5", form.hours)
            assertEquals(18, form.mainStoryHours)
            assertEquals(130, form.platformId)
            assertContentEquals(
                arrayOf("Nintendo Switch", "PC (Microsoft Windows)"),
                form.platforms.map { it.name }.toTypedArray(),
            )
            assertContentEquals(arrayOf("43"), form.editions?.map { it.id }?.toTypedArray())
            assertContentEquals(
                arrayOf("Steam", "Gog", "EpicGames", "MicrosoftStore", "NintendoEShop", "OtherStore"),
                form.places,
            )
            assertEquals("", form.startedOn)
        }

    @Test
    fun aSaveSendsWhatWasChosenByName() =
        runFacadeTest {
            val log = signedInGame().log
            log.open()
            advanceUntilIdle()

            log.setVerdict("Loved")
            log.setEdition("43")
            log.chooseCopyKind("Subscription")
            log.togglePlace("GamePass")
            log.setStatus("completed")
            log.setFinishedOn("2026-12-01")
            log.save()
            advanceUntilIdle()

            val patch = patches.single()
            assertEquals("\"3\"", patch.headers["If-Match"])
            assertEquals(
                """{"status":"completed","rating":"love","started_on":null,"finished_on":"2026-12-01",""" +
                    """"owned_copy":{"kind":"subscription","places":["game_pass"]},"edition_id":43}""",
                (patch.body as TextContent).text,
            )
            assertEquals(1, log.state.get().savedCount)
        }

    @Test
    fun aClearedNoteIsSentAfterASaveThatCouldNotBeChecked() =
        runFacadeTest {
            val log = signedInGame().log
            log.open()
            advanceUntilIdle()
            entry = { throw IOException("connection dropped") }
            log.setNotes("secret")
            log.save()
            advanceUntilIdle()
            assertEquals("Network", log.state.get().problem)
            assertEquals(
                true,
                log.state
                    .get()
                    .form
                    ?.saveUnknown,
            )
            // A removal is asked about in its own words: its answer also takes the game out.
            log.remove(false)
            advanceUntilIdle()
            assertEquals(
                false,
                log.state
                    .get()
                    .form
                    ?.saveUnknown,
            )
            assertEquals(
                true,
                log.state
                    .get()
                    .form
                    ?.removes,
            )
            log.keepEditing()
            advanceUntilIdle()

            // The server took the save: it holds the note at the next version.
            entry = { json(ENTRY.replace(""""version":3""", """"version":4,"notes":"secret"""")) }
            patches.clear()
            log.setNotes("")
            log.save()
            advanceUntilIdle()

            val patch = patches.single()
            assertEquals("\"4\"", patch.headers["If-Match"])
            assertEquals("""{"notes":null}""", (patch.body as TextContent).text)
            assertEquals(1, log.state.get().savedCount)
        }

    @Test
    fun aGameRemovedElsewhereLeavesTheTypedTextOnScreen() =
        runFacadeTest {
            val log = signedInGame().log
            log.open()
            advanceUntilIdle()
            entry = { request ->
                if (request.method.value == "PATCH") {
                    json("""{"error":{"code":"precondition_failed"}}""", HttpStatusCode.PreconditionFailed)
                } else {
                    json("""{"error":{"code":"not_found"}}""", HttpStatusCode.NotFound)
                }
            }

            log.setNotes("Mine")
            log.save()
            advanceUntilIdle()

            val view = log.state.get()
            assertEquals("Open", view.kind)
            assertEquals("NotInCollection", view.problem)
            assertEquals("Mine", view.form?.notes)
            assertEquals(0, view.savedCount)
        }

    @Test
    fun aVersionThatDoesNotLoadIsTheOneThePageNamesAndTheRowActsOn() =
        runFacadeTest {
            val game = signedInGame()
            failingId = "43"

            game.showVersion(43)
            advanceUntilIdle()

            val view = game.state.get()
            assertEquals(DetailPhase.Failed, view.phase)
            assertEquals("Zelda: Master Edition", view.game?.name)
            game.picker.open(game.libraryGameId)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Completed)
            advanceUntilIdle()
            assertEquals("/v1/me/library/43", patches.single().url.encodedPath)
        }

    @Test
    fun anEditionThatComesWithoutItsFamilyIsTheGameBothControlsActOn() =
        runFacadeTest {
            val game = signedInGame()

            game.showVersion(43)
            advanceUntilIdle()

            assertEquals(43, game.libraryGameId)

            game.log.open()
            advanceUntilIdle()
            game.log.setNotes("Mine")
            game.log.save()
            advanceUntilIdle()
            game.picker.open(game.libraryGameId)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Completed)
            advanceUntilIdle()

            assertEquals(List(2) { "/v1/me/library/43" }, patches.map { it.url.encodedPath })
        }
}
