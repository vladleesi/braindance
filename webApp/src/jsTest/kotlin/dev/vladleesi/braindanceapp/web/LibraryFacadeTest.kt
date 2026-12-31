// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.ListHeader
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryAccount
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.koin.core.module.Module
import org.koin.dsl.module
import org.w3c.dom.Storage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val GAME_ID = 42
private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

// The server writes six fraction digits. 23:30 UTC is the 14th in UTC and the 15th in Kolkata, where the build pins
// Chrome.
private const val ADDED_AT = "2026-12-14T23:30:00.123456Z"

/** The library as the web app sees it: through the facade, the page-wide repository, and a mock backend. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class LibraryFacadeTest : FacadeTest() {
    private var standing: String? = null
    private var listed = false
    private var listPublic = false

    /** How many writes the server took, which its overview's validator counts. */
    private var writes = 0

    /** The `If-Match` of each PATCH of the list, as the server saw it. */
    private val listIfMatches = mutableListOf<String?>()

    private fun backendApp(extraModules: List<Module> = emptyList()): BraindanceWeb =
        app(extraModules = extraModules) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/auth/password" ->
                    json("""{"access_token":"a","expires_in":900,"session_id":"s","user_id":"ann"}""")
                path == "/v1/auth/logout" -> json("{}")
                path == "/v1/auth/refresh" -> failure(HttpStatusCode.Unauthorized)
                path == "/v1/me" ->
                    json(
                        """{"id":"ann","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                            """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}""",
                    )
                path == "/v1/me/sessions" || path == "/v1/me/passkeys" -> json("[]")
                path == "/v1/me/profile" ->
                    json(
                        """{"handle":"Ann_Plays","display_name":null,"bio":null,"public_profile":true,""" +
                            """"show_games":true,"show_wishlist":true,"hidden":false}""",
                    )
                path == "/v1/me/library/overview" -> overviewAnswer(request.headers[HttpHeaders.IfNoneMatch])
                path == "/v1/me/library" -> json(shelf())
                path == "/v1/me/games/$GAME_ID" -> json(gameState())
                path == "/v1/me/lists/$LIST_ID/games" ->
                    json(
                        """{"list":{"id":"$LIST_ID","name":"Co-op","description":null,"game_count":0,""" +
                            """"deleted":false,"version":1,"created_at":"2026-12-01T00:00:00Z",""" +
                            """"updated_at":"2026-12-01T00:00:00Z"},"items":[],"total":0,"next_cursor":null}""",
                    )
                path == "/v1/me/lists/$LIST_ID" && request.method.value == "PATCH" -> {
                    listIfMatches += request.headers[HttpHeaders.IfMatch]
                    writes += 1
                    json(
                        """{"id":"$LIST_ID","name":"Renamed","description":null,"game_count":0,"deleted":false,""" +
                            """"version":2,"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}""",
                    )
                }
                path == "/v1/me/library/$GAME_ID" && request.method.value == "PATCH" -> {
                    standing = "playing"
                    writes += 1
                    json(entry())
                }
                else -> json("{}")
            }
        }

    /** As the server answers: under a validator that changes with the library, and with 304 while it has not. */
    private fun MockRequestHandleScope.overviewAnswer(ifNoneMatch: String?): HttpResponseData {
        val validator = "\"s$writes-$standing-$listed-$listPublic\""
        val headers =
            headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ETag to listOf(validator))
        if (ifNoneMatch == validator) return respond("", HttpStatusCode.NotModified, headers)
        return respond(overview(), headers = headers)
    }

    private fun overview(): String {
        val lists =
            if (listed) {
                """{"id":"$LIST_ID","name":"Co-op","description":null,"game_count":0,"deleted":false,"version":1,""" +
                    """"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z","covers":[],""" +
                    """"public":$listPublic}"""
            } else {
                ""
            }
        return """{"collection":{"total":0,"playing":0,"completed":0,"backlog":0,"paused":0,"dropped":0},""" +
            """"wishlist":0,"lists":[$lists],""" +
            """"limits":{"games":5000,"lists":50,"games_per_list":500,"list_games_total":5000}}"""
    }

    /** The collection as the server holds it: the game, once a change to it was applied. */
    private fun shelf(): String {
        val held =
            standing?.let {
                """{"igdb_game_id":$GAME_ID,"status":"$it","added_at":"$ADDED_AT","version":1,""" +
                    """"game":{"name":"Zelda","adult":false}}"""
            }
        return """{"items":[${held.orEmpty()}],"total":${if (held == null) 0 else 1},"next_cursor":null}"""
    }

    private fun gameState(): String {
        val shown = standing?.let { """{"status":"$it","added_at":"2026-12-01T00:00:00Z","version":1}""" } ?: "null"
        return """{"entry":$shown,"list_ids":[]}"""
    }

    private fun entry() =
        """{"igdb_game_id":$GAME_ID,"status":"$standing","removed":false,"version":1,""" +
            """"added_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}"""

    private fun TestScope.signIn(app: BraindanceWeb) {
        val signIn = app.openSignIn(null).alsoDisposeLater { dispose() }
        signIn.setEmail("ann@example.com")
        signIn.continueWithEmail()
        signIn.signIn("a password")
        advanceUntilIdle()
    }

    private fun Storage.keys(): Set<String> = (0 until length).mapNotNull(::key).toSet()

    @Test
    fun aGuestAtALibraryAddressSendsNoLibraryRequest() =
        runFacadeTest {
            val app = backendApp()
            advanceUntilIdle()
            val library = app.openLibrary(LibrarySection.Playing).alsoDisposeLater { dispose() }
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(LibraryAccountKind.SignedOut, library.state.get().account)
            assertEquals(LibraryAccountKind.SignedOut, list.state.get().account)
            assertEquals(GameLibraryKind.SignedOut, game.library.get().kind)
            assertEquals(0, requestsTo("/v1/me/library") + requestsTo("/v1/me/games") + requestsTo("/v1/me/lists"))
        }

    @Test
    fun aListHasItsOwnLinkToShareOnceItIsKnown() =
        runFacadeTest {
            listed = true
            val app = backendApp()
            val guest = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            // A guest's list is not known, so it has no link.
            assertNull(guest.state.get().shareUrl)
            signIn(app)
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(
                "Co-op",
                list.state
                    .get()
                    .header
                    ?.name,
            )
            assertFalse(list.state.get().notFound)
            assertEquals("$TEST_WEB/lists/$LIST_ID", list.state.get().shareUrl)
        }

    @Test
    fun aPublicListOnAPublicProfileIsSharedByTheFirstEightCharactersOfItsId() =
        runFacadeTest {
            listed = true
            listPublic = true
            val app = backendApp()
            signIn(app)
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals("$TEST_WEB/u/Ann_Plays/lists/${LIST_ID.take(8)}", list.state.get().shareUrl)
        }

    @Test
    fun aPrivateListIsStillSharedByItsWholeOwnerAddress() =
        runFacadeTest {
            listed = true
            listPublic = false
            val app = backendApp()
            signIn(app)
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals("$TEST_WEB/lists/$LIST_ID", list.state.get().shareUrl)
        }

    @Test
    fun aListSavesTheFieldsTheFormTouchedAfterReadingAndTellsHowItEnded() =
        runFacadeTest {
            listed = true
            val app = backendApp()
            signIn(app)
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            val shown = checkNotNull(list.state.get().header)
            val ended = mutableListOf<ListSaveView>()

            list.save(shown, "Renamed", null, null) { ended += it }
            advanceUntilIdle()

            assertEquals(listOf(null), ended.map { it.problem })
            assertEquals(listOf<String?>("\"1\""), listIfMatches, "the version that was read")
            assertEquals(
                "Renamed",
                list.state
                    .get()
                    .header
                    ?.name,
            )
        }

    @Test
    fun aSaveNamesTheFieldsThatDifferFromWhatTheFormShowedAndAProblemWithAField() =
        runFacadeTest {
            listed = true
            val app = backendApp()
            signIn(app)
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            val shown = checkNotNull(list.state.get().header)
            val ended = mutableListOf<ListSaveView>()

            // The form showed another name than the server holds, so nothing is sent and the difference is named.
            val old = ListHeaderView(ListHeader(LIST_ID, "Old name", null, 0, false))
            list.save(old, "Mine", null, null) { ended += it }
            list.save(shown, "   ", null, null) { ended += it }
            advanceUntilIdle()

            val changed = ended.first()
            assertEquals(ListProblemKey.Changed, changed.problem)
            assertEquals("Co-op", changed.now?.name)
            assertEquals(ListProblemKey.Name, ended.last().problem)
            assertEquals(emptyList(), listIfMatches)
        }

    @Test
    fun theCountOfAccountChangesGrowsWhenAnotherAccountSignsIn() =
        runFacadeTest {
            listed = true
            val app = backendApp()
            val list = app.openLibraryList(LIST_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            val before = list.state.get().accountChanges
            signIn(app)
            advanceUntilIdle()
            assertTrue(list.state.get().accountChanges > before)
            val signedIn = list.state.get().accountChanges
            takeOver("bob")
            advanceUntilIdle()
            assertTrue(list.state.get().accountChanges > signedIn, "another account, with no sign-out between")
        }

    @Test
    fun everyAccountStateOfTheLibraryHasAFacadeKind() {
        // A state without a kind would throw in the facade the first time it showed, so each is mapped here.
        for (account in LibraryAccount.entries) assertEquals(account.name, account.toKind().name)
    }

    @Test
    fun aShelfRowCarriesTheDayItWasAddedFromTheServersSixDigitDate() =
        runFacadeTest {
            standing = "playing"
            val app = backendApp()
            signIn(app)
            val library = app.openLibrary(LibrarySection.All).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            val card =
                library.state
                    .get()
                    .results
                    ?.cards
                    ?.single()
            // The build pins the browser to Kolkata (webApp/build.gradle.kts), where 23:30 UTC on the 14th is the 15th.
            assertEquals("Dec 15, 2026", card?.addedText)
        }

    @Test
    fun aGameAddedFromAnotherPageShowsWhenTheLibraryIsShownAgain() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val library = app.openLibrary(LibrarySection.All).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            library.revalidate()
            advanceUntilIdle()
            assertEquals(
                0,
                library.state
                    .get()
                    .results
                    ?.cards
                    ?.size,
            )

            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Playing)
            advanceUntilIdle()
            library.revalidate()
            advanceUntilIdle()

            assertEquals(
                1,
                library.state
                    .get()
                    .results
                    ?.cards
                    ?.size,
                "the game added elsewhere is on the page",
            )
        }

    @Test
    fun aSignedInPageReadsTheGameOnceAndAChangeShowsAtOnceAndSavesInTheBackground() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(GameLibraryKind.NotInLibrary, game.library.get().kind)
            assertEquals(1, requestsTo("/v1/me/games/$GAME_ID"))
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Playing)
            runCurrent()
            assertEquals(GameLibraryKind.InCollection, game.library.get().kind)
            assertEquals(
                NoticeKind.AddedToStatus,
                app.libraryNotices.state
                    .get()
                    ?.kind,
            )
            advanceUntilIdle()
            assertEquals(1, requests.count { it.startsWith("PATCH /v1/me/library/$GAME_ID") })
        }

    @Test
    fun aChangeIsSavedEvenWhenThePickerAndThePageAreGone() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val game = app.openGame(GAME_ID)
            advanceUntilIdle()
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Playing)
            game.dispose()
            advanceUntilIdle()
            assertEquals(
                1,
                requests.count {
                    it.startsWith("PATCH /v1/me/library/$GAME_ID")
                },
                "saved after the holder was disposed",
            )
            val before = requests.size
            game.picker.pickStatus(LibraryStatusKey.Completed)
            game.toggleWishlist()
            advanceUntilIdle()
            assertEquals(before, requests.size, "commands on a disposed holder do nothing")
        }

    @Test
    fun aDisposedPickerPublishesNothingWhenTheLibraryChangesAfterwards() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val gone = app.openGame(GAME_ID)
            advanceUntilIdle()
            gone.picker.open(GAME_ID)
            advanceUntilIdle()
            val atDispose = gone.picker.state.get()
            gone.dispose()

            val other = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            other.picker.open(GAME_ID)
            advanceUntilIdle()
            other.picker.pickStatus(LibraryStatusKey.Playing)
            advanceUntilIdle()

            assertSame(atDispose, gone.picker.state.get(), "a picker that is gone publishes no new view")
            assertEquals(
                StandingKind.InCollection,
                other.picker.state
                    .get()
                    .standing,
                "the live picker saw the change",
            )
            val before = requests.size
            gone.picker.open(GAME_ID)
            gone.picker.retry()
            gone.picker.close()
            gone.picker.pickStatus(LibraryStatusKey.Completed)
            gone.picker.removeFromCollection()
            gone.picker.removeFromWishlist()
            gone.picker.toggleList(LIST_ID)
            assertEquals(ListProblemKey.NotAvailable, gone.picker.createList("A list"))
            advanceUntilIdle()
            assertEquals(before, requests.size, "every command of a disposed picker does nothing")
        }

    @Test
    fun aPickerFollowsItsOwnViewModelSoItsViewsEndWithIt() =
        runFacadeTest {
            var repository: LibraryRepository? = null
            // The graph builds its session end listeners with the session manager, the library's first user.
            val probe =
                module {
                    single<SessionEndListener> {
                        repository = get<LibraryRepository>()
                        SessionEndListener {}
                    }
                }
            val app = backendApp(extraModules = listOf(probe))
            signIn(app)
            val holder = HolderScope()
            val viewModel = holder.viewModel("picker") { CollectionPickerViewModel(checkNotNull(repository)) }
            val scopeJob = viewModel.viewModelScope.coroutineContext.job
            val before = scopeJob.children.count()

            CollectionPicker(viewModel, isDisposed = { holder.disposed })

            assertEquals(before + 1, scopeJob.children.count(), "the views are followed in the view model's own scope")
            holder.dispose()
            advanceUntilIdle()
            assertEquals(0, scopeJob.children.count(), "nothing of the picker is left running")
        }

    @Test
    fun signingOutEmptiesTheLibraryAndItsUndo() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Playing)
            advanceUntilIdle()
            val notice = app.libraryNotices.state.get()
            assertTrue(notice != null && notice.canUndo)
            app.session.signOut()
            advanceUntilIdle()
            assertNull(app.libraryNotices.state.get(), "the notice and its Undo go with the session")
            assertEquals(GameLibraryKind.SignedOut, game.library.get().kind)
            val before = requests.size
            app.libraryNotices.undo(notice!!.id)
            advanceUntilIdle()
            assertEquals(before, requests.size)
        }

    @Test
    fun theLibraryKeepsNoDataInBrowserStorageAndOnlyTheSessionFlagIsThere() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Backlog)
            advanceUntilIdle()
            assertEquals(
                setOf("braindance.signedIn"),
                window.localStorage.keys(),
                "no library data in localStorage; the look preferences are TypeScript's, in their own module",
            )
            assertTrue(window.sessionStorage.keys().isEmpty(), "none in sessionStorage")
            val stored = window.localStorage.keys().mapNotNull(window.localStorage::getItem)
            assertTrue(stored.none { "playing" in it || "backlog" in it || "$GAME_ID" in it }, "$stored")
        }

    @Test
    fun theLibraryObservablesFollowTheBridgeRules() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            val library = app.openLibrary(LibrarySection.All).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            // The same instance until the value changes.
            val firstGame = game.library.get()
            val firstLibrary = library.state.get()
            val firstNotice = app.libraryNotices.state.get()
            runCurrent()
            assertSame(firstGame, game.library.get())
            assertSame(firstLibrary, library.state.get())
            assertSame(firstNotice, app.libraryNotices.state.get())
            // Each listener is told once per change, and never while subscribing.
            var told = 0
            app.libraryNotices.state.subscribe { told++ }
            assertEquals(0, told)
            game.picker.open(GAME_ID)
            advanceUntilIdle()
            game.picker.pickStatus(LibraryStatusKey.Completed)
            runCurrent()
            assertEquals(1, told)
            // A disposed holder never changes again.
            library.dispose()
            val frozen = library.state.get()
            game.picker.pickStatus(LibraryStatusKey.Dropped)
            advanceUntilIdle()
            assertSame(frozen, library.state.get())
            assertFalse(requests.isEmpty())
        }

    private fun TestScope.pickPlaying(app: BraindanceWeb) {
        val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
        advanceUntilIdle()
        game.picker.open(GAME_ID)
        advanceUntilIdle()
        game.picker.pickStatus(LibraryStatusKey.Playing)
        advanceUntilIdle()
    }

    @Test
    fun everySessionEndReachesTheListenersOfTheGraph() =
        runFacadeTest {
            var ended = 0
            val probe = module { single<SessionEndListener> { SessionEndListener { ended += 1 } } }
            val app = backendApp(extraModules = listOf(probe))
            signIn(app)
            val afterSignIn = ended
            assertTrue(afterSignIn >= 1, "a new sign-in starts from nothing")
            app.session.signOut()
            advanceUntilIdle()
            assertTrue(ended > afterSignIn, "signing out reaches the listener")
        }

    @Test
    fun aNewSignInAsTheSameAccountStillEmptiesTheLibrary() =
        runFacadeTest {
            val app = backendApp()
            signIn(app)
            pickPlaying(app)
            val notice = app.libraryNotices.state.get()
            assertTrue(notice != null && notice.canUndo)
            val gameReads = requestsTo("/v1/me/games/$GAME_ID")
            // The session never shows signed out in between, so only the session manager's own call can empty it. The
            // sign-in screen refuses a second sign-in while one account is signed in, so the manager is called itself.
            takeOver("ann")
            advanceUntilIdle()
            assertNull(app.libraryNotices.state.get(), "the first session's notice and Undo are gone")
            val game = app.openGame(GAME_ID).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(gameReads + 1, requestsTo("/v1/me/games/$GAME_ID"), "the game is read again, not reused")
            assertEquals(GameLibraryKind.InCollection, game.library.get().kind)
        }
}
