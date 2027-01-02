// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.testing.TEST_SIGN_UP_KEY
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.library.ImportPlatform
import dev.vladleesi.braindanceapp.ui.library.ImportRemotes
import dev.vladleesi.braindanceapp.ui.library.ImportViewModel
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals

/**
 * One thing a player does that visit counting follows. The same actions are performed on every platform, and the table
 * [countedScenarios] says which events each series of them must give. A part that counts more adds its actions here,
 * such as opening a page, a link or the share menu, and its rows to the table.
 */
sealed interface CountedAction {
    /** Types a search that the server answers with [found] games. */
    data class Search(
        val found: Int,
    ) : CountedAction

    /** Opens a result and adds that game to the library with [status]. */
    data class AddToLibrary(
        val status: LibraryStatus,
    ) : CountedAction

    /** Signs in to a new account by [method]. */
    data class SignUp(
        val method: LoginMethod,
    ) : CountedAction

    /** Moves the game that was added last to another status. */
    data class MoveTo(
        val status: LibraryStatus,
    ) : CountedAction

    /** Takes the game that was added last off its shelf. */
    data object RemoveFromLibrary : CountedAction

    /** Presses Undo on the notice that is showing. */
    data object UndoLast : CountedAction

    /** Makes a new list. */
    data object CreateList : CountedAction

    /** Makes the list that was made last public. */
    data object MakeListPublic : CountedAction

    /** Picks [games] games by their covers and imports them. */
    data class Import(
        val games: Int,
    ) : CountedAction
}

/** The actions in order, and the events a player's visit counting must receive for them, as name and parameters. */
class CountedScenario(
    val name: String,
    val actions: List<CountedAction>,
    val expected: List<Pair<String, Map<String, String>>>,
)

private typealias Expected = Pair<String, Map<String, String>>

private fun searched(results: String): Expected = "search" to mapOf("results" to results)

private fun added(status: String): Expected = "library_add" to mapOf("status" to status)

private fun signedUp(method: String): Expected = "sign_up" to mapOf("method" to method)

private val addedPlaying: Expected = added("playing")

private val addedBacklog: Expected = added("backlog")

private val listCreated: Expected = "list_create" to emptyMap()

private val listMadePublic: Expected = "make_public" to mapOf("content_type" to "list")

/** Every series of actions that all platforms are held to. Each name and value is the one `docs/analytics.md` gives. */
val countedScenarios: List<CountedScenario> =
    listOf(
        CountedScenario(
            name = "Search, open a result, add it to the library",
            actions = listOf(CountedAction.Search(found = 5), CountedAction.AddToLibrary(LibraryStatus.Playing)),
            expected = listOf(searched("1-9"), addedPlaying),
        ),
        CountedScenario(
            name = "Searches that find nothing and many, then an add to the wishlist",
            actions =
                listOf(
                    CountedAction.Search(found = 0),
                    CountedAction.Search(found = 12),
                    CountedAction.AddToLibrary(LibraryStatus.Wishlist),
                ),
            expected = listOf(searched("0"), searched("10+"), added("wishlist")),
        ),
        CountedScenario(
            name = "Add a game, remove it, take the removal back",
            actions =
                listOf(
                    CountedAction.AddToLibrary(LibraryStatus.Playing),
                    CountedAction.RemoveFromLibrary,
                    CountedAction.UndoLast,
                ),
            expected = listOf(addedPlaying),
        ),
        CountedScenario(
            name = "Add a game to the wishlist, then move it to the collection and on",
            actions =
                listOf(
                    CountedAction.AddToLibrary(LibraryStatus.Wishlist),
                    CountedAction.MoveTo(LibraryStatus.Playing),
                    CountedAction.MoveTo(LibraryStatus.Completed),
                ),
            expected = listOf(added("wishlist")),
        ),
        CountedScenario(
            name = "Add a game, remove it, add it again by hand",
            actions =
                listOf(
                    CountedAction.AddToLibrary(LibraryStatus.Playing),
                    CountedAction.RemoveFromLibrary,
                    CountedAction.AddToLibrary(LibraryStatus.Backlog),
                ),
            expected = listOf(addedPlaying, addedBacklog),
        ),
        CountedScenario(
            name = "Add a game, remove it, take it back, remove it again, add it by hand",
            actions =
                listOf(
                    CountedAction.AddToLibrary(LibraryStatus.Playing),
                    CountedAction.RemoveFromLibrary,
                    CountedAction.UndoLast,
                    CountedAction.RemoveFromLibrary,
                    CountedAction.AddToLibrary(LibraryStatus.Backlog),
                ),
            expected = listOf(addedPlaying, addedBacklog),
        ),
        CountedScenario(
            name = "Sign up, create a list, make it public",
            actions =
                listOf(
                    CountedAction.SignUp(LoginMethod.Email),
                    CountedAction.CreateList,
                    CountedAction.MakeListPublic,
                ),
            expected = listOf(signedUp("email"), listCreated, listMadePublic),
        ),
        CountedScenario(
            name = "Import three picked games",
            actions = listOf(CountedAction.Import(games = 3)),
            expected = listOf("library_import" to mapOf("import_source" to "picks", "games" to "1-9")),
        ),
        CountedScenario(
            name = "Sign up with Google, add a game, create a list",
            actions =
                listOf(
                    CountedAction.SignUp(LoginMethod.Google),
                    CountedAction.AddToLibrary(LibraryStatus.Backlog),
                    CountedAction.CreateList,
                ),
            expected = listOf(signedUp("google"), addedBacklog, listCreated),
        ),
    )

/**
 * A place that performs [CountedAction]s through its own real code and counts into [analytics]. Search, sign-in and
 * import are the same shared code everywhere, so they are performed here, over a mock backend on [dispatcher]. The
 * library is not:
 * the web counts from its in-memory library and the phones from the sync of the offline one, so each path says how it
 * adds a game, makes a list and makes it public, and lets time pass for the answers.
 */
abstract class CountedPath(
    private val dispatcher: TestDispatcher,
    protected val analytics: RecordingAnalytics,
) {
    private var searches = 0

    /** Adds a game the player opened from a search result, and returns once the library has answered. */
    protected abstract suspend fun addToLibrary(status: LibraryStatus)

    /** Moves the game that was added last to [status]. */
    protected abstract suspend fun moveTo(status: LibraryStatus)

    protected abstract suspend fun removeFromLibrary()

    protected abstract suspend fun undoLast()

    protected abstract suspend fun createList()

    protected abstract suspend fun makeListPublic()

    /** Lets the answers of the mock backend and of the library arrive. */
    protected abstract fun letAnswersArrive()

    /** Performs every action of [scenario] and checks the events that arrived against its table row. */
    suspend fun run(scenario: CountedScenario) {
        analytics.clear()
        scenario.actions.forEach { perform(it) }
        assertEquals(scenario.expected, analytics.reported, scenario.name)
    }

    private suspend fun perform(action: CountedAction) {
        when (action) {
            is CountedAction.Search -> search(action.found)
            is CountedAction.SignUp -> signUp(action.method)
            is CountedAction.AddToLibrary -> addToLibrary(action.status)
            is CountedAction.MoveTo -> moveTo(action.status)
            CountedAction.RemoveFromLibrary -> removeFromLibrary()
            CountedAction.UndoLast -> undoLast()
            CountedAction.CreateList -> createList()
            CountedAction.MakeListPublic -> makeListPublic()
            is CountedAction.Import -> import(action.games)
        }
        letAnswersArrive()
    }

    private fun search(found: Int) {
        val client =
            mockBackendClient(dispatcher) {
                respondJson((0 until found).joinToString(",", "[", "]") { card(it) })
            }
        val viewModel =
            GameSearchViewModel(GameSearchRepo(GamesRemote(client)), dispatcher.scheduler.timeSource, analytics)
        searches += 1
        viewModel.onSearch("game $searches")
        letAnswersArrive()
    }

    private suspend fun signUp(method: LoginMethod) {
        val client =
            mockBackendClient(dispatcher) { request ->
                when (request.url.encodedPath.trimStart('/')) {
                    "v1/auth/email/verify", "v1/auth/google/token" -> respondJson(NEW_ACCOUNT)
                    "v1/auth/nonce" -> respondJson(NONCE)
                    else -> respondJson("{}", HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        val auth =
            AuthRepository(
                remote,
                SessionManager(remote, MemoryTokenStore()),
                DeviceName { null },
                analytics = analytics,
            )
        when (method) {
            LoginMethod.Email -> auth.emailVerify("ann@example.test", "123456", TEST_SIGN_UP_KEY)
            LoginMethod.Google -> auth.signInWith(NativeProvider.Google) { ProviderCredential("id-token") }
            else -> error("The table has no sign-in by $method")
        }
    }

    private suspend fun import(games: Int) {
        val client =
            mockBackendClient(dispatcher) { request ->
                when (request.url.encodedPath.trimStart('/')) {
                    "v1/games/popular" ->
                        respondJson(
                            (0 until games).joinToString(",", "[", "]") { card(it) },
                        )
                    "v1/me/library/imports" -> respondJson(IMPORTS_OPEN)
                    "v1/me/library/imports/games" -> {
                        // The answer names the import it was asked about.
                        val sent = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                        respondJson(imported(games, sent.getValue("import_id").jsonPrimitive.content))
                    }
                    else -> respondJson("{}", HttpStatusCode.NotFound)
                }
            }
        val sessions = SessionManager(AuthRemote(client), MemoryTokenStore())
        sessions.signedIn(TokenResponse(accessToken = "a", expiresIn = 900, sessionId = "s", userId = "u"))
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val remote = LibraryRemote(client)
        val library =
            RemoteLibraryRepository(remote, sessions.state, sessions::endSessionOf, scope, analytics = noAnalytics)
        val search = GameSearchViewModel(GameSearchRepo(GamesRemote(client)), analytics = noAnalytics)
        val remotes = ImportRemotes(remote, GamesRemote(client), ProfileRemote(client))
        val viewModel = ImportViewModel(library, remotes, search, sessions, analytics)
        viewModel.load()
        // The account is known before anything is picked for it.
        letAnswersArrive()
        viewModel.choosePlatform(ImportPlatform.Steam)
        letAnswersArrive()
        (1..games).forEach(viewModel::toggle)
        viewModel.next()
        viewModel.answer(LibraryStatus.Backlog)
        viewModel.next()
        letAnswersArrive()
        viewModel.startImport()
        letAnswersArrive()
        library.close()
        scope.cancel()
    }

    private fun imported(
        games: Int,
        importId: String,
    ): String {
        val results = (1..games).joinToString(",") { """{"igdb_game_id":$it,"result":"added","status":"backlog"}""" }
        return """{"import":{"id":"$importId","source":"picks","created_at":"$NOW",""" +
            """"added":$games,"moved":0,"updated":0},"results":[$results]}"""
    }

    private fun card(index: Int) = """{"id":${index + 1},"name":"Game $index","first_release_date":1500000000}"""

    private companion object {
        const val NEW_ACCOUNT =
            """{"access_token":"a","expires_in":900,"session_id":"s","user_id":"u","new_user":true}"""
        const val NONCE = """{"nonce":"n","expires_in":300}"""
        const val NOW = "2026-12-29T10:00:00Z"
        const val IMPORTS_OPEN =
            """{"now":"$NOW","open":true,"limits":{"rows_per_request":100,"rows_per_day":10000,""" +
                """"imports_per_day":50},"sources":{"steam":{"available":false,"connected":false}},"recent":[]}"""
    }
}
