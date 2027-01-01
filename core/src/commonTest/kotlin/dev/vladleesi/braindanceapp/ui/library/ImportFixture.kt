// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant

/**
 * The import over the real client and session manager, against [ImportServer]. A test signs accounts in and out as
 * the web app's graph does: the session manager tells the library and the import when a session ends.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class ImportFixture : ViewModelTest() {
    protected val server = ImportServer()
    protected val analytics = RecordingAnalytics()
    protected val clock = FixedClock(Instant.parse("2026-12-29T10:00:00Z"))
    private val scope = CoroutineScope(dispatcher + SupervisorJob())

    /** What the import counts with. A test may set another before [open]. */
    protected var counting: Analytics = analytics
    protected lateinit var sessions: SessionManager
    protected lateinit var auth: AuthRepository
    protected lateinit var library: RemoteLibraryRepository
    protected lateinit var import: ImportViewModel
    private lateinit var client: HttpClient

    protected val state: ImportState get() = import.state.value

    protected fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                library.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    /** Builds the graph, signs [user] in, or nobody, and shows the page. */
    protected suspend fun TestScope.open(user: String? = ANN) {
        client = server.client(dispatcher) { sessions }
        var onEnded = {}
        sessions = SessionManager(AuthRemote(client), MemoryTokenStore(), clock = clock, onEnded = { onEnded() })
        sessions.restore()
        library =
            RemoteLibraryRepository(
                LibraryRemote(client),
                sessions.state,
                sessions::endSessionOf,
                scope,
                // Recorded with the import's own count, so that a game counted as added one by one shows.
                analytics = analytics,
            )
        import =
            ImportViewModel(
                library = library,
                remotes = ImportRemotes(LibraryRemote(client), GamesRemote(client), ProfileRemote(client)),
                search = GameSearchViewModel(GameSearchRepo(GamesRemote(client)), analytics = noAnalytics),
                sessions = sessions,
                analytics = counting,
                clock = clock,
                time = testScheduler.timeSource,
            )
        auth =
            AuthRepository(
                AuthRemote(client),
                sessions,
                DeviceName { null },
                analytics = noAnalytics,
                onAccountLeft = { import.accountLeft(it) },
            )
        onEnded = {
            library.sessionEnded()
            import.sessionEnded()
        }
        if (user != null) signIn(user)
        import.load()
        advanceUntilIdle()
    }

    protected suspend fun TestScope.signIn(user: String) {
        sessions.signedIn(tokens(user))
        advanceUntilIdle()
    }

    protected fun tokens(user: String) =
        TokenResponse(
            accessToken = "token-$user",
            expiresIn = 900,
            refreshToken = "refresh-$user",
            sessionId = "session-$user",
            userId = user,
        )

    /** Ends the session as a refused refresh does: nobody asked for it. */
    protected suspend fun TestScope.sessionEndsByItself(user: String = ANN) {
        sessions.endSessionOf(user)
        runCurrent()
    }

    /** Picks the games [ids] through the page's search, which serves up to 200 of them for one query. */
    protected fun TestScope.pick(ids: IntRange) {
        if (state.step == ImportStep.Platform) {
            import.choosePlatform(ImportPlatform.PlayStation)
            advanceUntilIdle()
        }
        for (hundred in ids.chunked(SEARCH_LIMIT)) {
            import.search.onSearch("from ${hundred.first()} to ${hundred.last()}")
            advanceUntilIdle()
            repeat(SEARCH_LIMIT / GameSearchRepo.PAGE_SIZE) {
                import.search.loadMore()
                advanceUntilIdle()
            }
            hundred.forEach(import::toggle)
        }
    }

    /** From the picks to the review of one answer for all of them. */
    protected fun TestScope.review(status: LibraryStatus = LibraryStatus.Backlog) {
        import.next()
        import.answer(status)
        import.next()
        advanceUntilIdle()
    }

    protected fun TestScope.pickAndImport(
        ids: IntRange,
        status: LibraryStatus = LibraryStatus.Backlog,
    ) {
        pick(ids)
        review(status)
        import.startImport()
    }

    /** A row of a pasted list, as the page's reader gives it. */
    protected fun row(
        number: Int,
        title: String? = "Game $number",
        gameId: Int? = null,
        status: LibraryStatus = LibraryStatus.Backlog,
    ) = ImportedRow(number, title, gameId, status, statusFromFile = false)

    /**
     * From the platforms to the questions about a pasted list, and on with [rows]. With [isHeld] only what is due runs,
     * so that a request the server holds is not timed out.
     */
    protected fun TestScope.paste(
        rows: List<ImportedRow>,
        isHeld: Boolean = false,
    ): Boolean {
        import.listSteps.openSource(ImportStep.Paste)
        import.listSteps.keepText(true)
        import.listSteps.askAboutText()
        val isTaken = import.listSteps.useRows("paste", rows, isNewInput = false)
        if (isHeld) runCurrent() else advanceUntilIdle()
        return isTaken
    }

    protected companion object {
        const val ANN = "ann"
        const val BOB = "bob"
        private const val SEARCH_LIMIT = 200
    }
}
