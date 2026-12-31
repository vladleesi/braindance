// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The import as the web app sees it: through the facade, the page-wide view model, and a mock backend. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportFacadeTest : FacadeTest() {
    private var collection = 5000

    /** While set, the overview answers only once it completes. */
    private var overviewGate: CompletableDeferred<Unit>? = null

    private fun backendApp(): BraindanceWeb =
        app { request ->
            when (request.url.encodedPath) {
                "/v1/games/popular" -> json("""[{"id":1,"name":"Game 1"}]""")
                "/v1/me/library/standings" -> json("""{"games":[]}""")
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
}
