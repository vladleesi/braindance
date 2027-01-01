// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The import as the web app sees it: through the facade, the page-wide view model, and a mock backend. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportFacadeTest : FacadeTest() {
    private var collection = 5000

    /** While set, the overview answers only once it completes. */
    private var overviewGate: CompletableDeferred<Unit>? = null

    private var canMatch = false

    /** The match calls the backend got. */
    private var matches = 0

    private fun backendApp(): BraindanceWeb =
        app { request ->
            when (request.url.encodedPath) {
                "/v1/games/popular" -> json("""[{"id":1,"name":"Game 1"}]""")
                "/v1/me/library/standings" -> json("""{"games":[]}""")
                "/v1/me/library/imports" -> json(importsInfo())
                "/v1/me/library/imports/match" -> {
                    matches++
                    json(
                        """{"results":[{"result":"matched","games":[{"id":7,"name":"Seven"}]},""" +
                            """{"result":"choose","games":[{"id":8,"name":"Eight"},{"id":9,"name":"Nine"}]}]}""",
                    )
                }
                "/v1/me/library/overview" -> {
                    overviewGate?.await()
                    json(
                        """{"collection":{"total":$collection,"playing":0,"completed":0,"backlog":$collection,""" +
                            """"paused":0,"dropped":0},"wishlist":0,"lists":[],""" +
                            """"limits":{"games":5000,"lists":50,"games_per_list":500,"list_games_total":5000}}""",
                    )
                }
                else -> json("{}")
            }
        }

    private fun importsInfo(): String {
        val matching = if (canMatch) ""","match_ids_per_request":100,"match_titles_per_request":20""" else ""
        return """{"now":"2026-12-30T10:00:00Z","open":true,"limits":{"rows_per_request":100,"rows_per_day":10000,""" +
            """"imports_per_day":50$matching},"sources":{"steam":{"available":false,"connected":false}}}"""
    }

    private fun row(
        number: Int,
        name: String,
        state: String = "playing",
        kind: String? = null,
        places: Array<String> = emptyArray(),
    ): ImportedRowInput =
        object : ImportedRowInput {
            override val row = number
            override val title = name
            override val gameId: Int? = null
            override val status = state
            override val statusFromFile = true
            override val rating = "like"
            override val hours = 12.5
            override val platformId = 6
            override val startedOn = "2024-01-02"
            override val finishedOn = "2024-02-03"
            override val notes = "Fine."
            override val noteShortened = true
            override val ownedKind = kind
            override val ownedPlaces = places
            override val allAchievements = true
        }

    private fun TestScope.review(holder: ImportHolder) {
        holder.choosePlatform("Steam")
        advanceUntilIdle()
        holder.toggle(1)
        holder.next()
        holder.answer("backlog")
        holder.next()
        runCurrent()
    }

    @Test
    fun theNextAccountSeesNothingOfTheLibraryOfTheOneBefore() =
        runFacadeTest {
            val app = backendApp()
            takeOver("ann")
            val holder = app.gameImport
            holder.show()
            advanceUntilIdle()
            review(holder)
            advanceUntilIdle()
            assertEquals(5000 to 1, holder.state.get().held to holder.state.get().overBy)

            collection = 0
            overviewGate = CompletableDeferred()
            takeOver("bob")
            runCurrent()
            review(holder)

            val view = holder.state.get()
            assertTrue(view.checking)
            assertEquals(0 to 0, view.held to view.overBy)
        }

    @Test
    fun theFirstSightOfASignedOutImportShowsNothingThatWasSearchedFor() =
        runFacadeTest {
            val app = backendApp()
            takeOver("ann")
            val holder = app.gameImport
            holder.show()
            advanceUntilIdle()
            holder.choosePlatform("Steam")
            advanceUntilIdle()
            holder.search.setText("zelda")
            advanceUntilIdle()
            var atFirstSight: String? = null
            holder.state.subscribe {
                val hidden = holder.state.get().platform == null
                if (hidden && atFirstSight == null) {
                    atFirstSight =
                        holder.search.state
                            .get()
                            .text
                }
            }

            app.session.signOut()
            advanceUntilIdle()

            assertEquals("", atFirstSight)
        }

    @Test
    fun aDeliberateSignOutGivesUpThePicksAndTheSearchText() =
        runFacadeTest {
            val app = backendApp()
            takeOver("ann")
            val holder = app.gameImport
            holder.show()
            advanceUntilIdle()
            holder.choosePlatform("Steam")
            advanceUntilIdle()
            holder.toggle(1)
            holder.search.setText("zelda")
            advanceUntilIdle()
            assertEquals(
                1,
                holder.state
                    .get()
                    .picks.size,
            )

            app.session.signOut()
            advanceUntilIdle()

            assertEquals(
                "",
                holder.search.state
                    .get()
                    .text,
            )
            takeOver("ann")
            advanceUntilIdle()
            assertEquals(
                0,
                holder.state
                    .get()
                    .picks.size,
            )
        }

    @Test
    fun theRowsOfAListArriveInTheReviewWithWhatTheySay() =
        runFacadeTest {
            canMatch = true
            val app = backendApp()
            takeOver("ann")
            val holder = app.gameImport
            holder.show()
            advanceUntilIdle()
            assertTrue(holder.state.get().canMatch)
            holder.openSource("Paste")
            runCurrent()
            assertEquals("Paste", holder.state.get().step)
            holder.askAboutText()

            val sent =
                holder.takeRows(
                    "paste",
                    arrayOf(row(1, "Seven", kind = "digital", places = arrayOf("steam")), row(2, "Which")),
                    isNewInput = true,
                )
            advanceUntilIdle()

            assertTrue(sent)
            val asked = holder.state.get()
            assertEquals("Match", asked.step)
            val question = asked.questions.single()
            assertEquals(listOf(2, "Which", "choose"), listOf(question.row, question.title, question.result))
            assertEquals(listOf(8, 9), question.games.map { it.id })

            holder.choose(2, 9)
            holder.next()
            advanceUntilIdle()

            val review = holder.state.get()
            assertEquals("Review", review.step)
            val imported = assertNotNull(review.rows.first { it.game.id == 7 }.imported)
            assertEquals("like", imported.rating)
            assertEquals(12.5, imported.hours)
            assertEquals(6, imported.platformId)
            assertEquals("2024-01-02" to "2024-02-03", imported.startedOn to imported.finishedOn)
            assertEquals(listOf("digital", "steam"), listOf(imported.ownedKind) + imported.ownedPlaces)
            assertTrue(imported.hasNotes && imported.allAchievements)
            assertTrue(imported.bringsSomething)
        }

    @Test
    fun aRowTheSharedCodeCannotReadSendsNothing() =
        runFacadeTest {
            canMatch = true
            val app = backendApp()
            takeOver("ann")
            val holder = app.gameImport
            holder.show()
            advanceUntilIdle()
            holder.openSource("Paste")
            holder.askAboutText()
            val unreadable =
                listOf(
                    row(2, "Status", state = "finished"),
                    row(2, "Places", places = arrayOf("steam")),
                )

            unreadable.forEach { bad ->
                assertFalse(holder.takeRows("paste", arrayOf(row(1, "Seven"), bad), isNewInput = true), bad.title)
                advanceUntilIdle()
            }

            assertEquals("Questions", holder.state.get().step)
            assertEquals(0, matches)
        }
}
