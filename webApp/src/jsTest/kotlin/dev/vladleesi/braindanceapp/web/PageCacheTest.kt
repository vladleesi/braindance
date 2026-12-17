// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.BrowserTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SignedInMarker
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.browser.window
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SIGNED_IN_KEY = "braindance.signedIn"

/** A page the browser restores from its back and forward cache never keeps showing an account that signed out. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PageCacheTest : FacadeTest() {
    private val steps = mutableListOf<String>()
    private val cache = FakePageCache()

    private fun guard(
        account: AuthState,
        marker: SignedInMarker,
        dropSession: () -> Unit = { steps += "drop (hidden=${cache.hidden})" },
        reload: () -> Unit = { steps += "reload (hidden=${cache.hidden})" },
    ): () -> Unit = PageCacheGuard({ account }, { marker }, dropSession, reload, cache).start()

    private val signedIn = AuthState.SignedIn("ann")

    @Test
    fun aPageGoingIntoTheCacheIsHiddenOnlyWhenAnAccountIsSignedInAndThePageIsKept() {
        guard(signedIn, SignedInMarker.User("ann"))
        cache.leave(persisted = false)
        assertFalse(cache.hidden, "a page that is not kept is left alone")
        cache.leave(persisted = true)
        assertTrue(cache.hidden, "a kept page of a signed-in account is hidden as it leaves")
    }

    @Test
    fun guestAndUnknownPagesAreNeverHiddenOrTouched() {
        for (account in listOf(AuthState.SignedOut, AuthState.Unknown)) {
            val own = FakePageCache()
            PageCacheGuard({ account }, { SignedInMarker.User("bob") }, { steps += "drop" }, { steps += "reload" }, own)
                .start()
            own.leave(persisted = true)
            own.come(persisted = true)
            assertEquals(0, own.changes, "$account: the page is never hidden or shown by the guard")
        }
        assertTrue(steps.isEmpty(), "nothing is dropped or reloaded: $steps")
    }

    @Test
    fun theSamePageIsShownAgainWhenTheFlagStillNamesItsAccount() {
        guard(signedIn, SignedInMarker.User("ann"))
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertFalse(cache.hidden)
        assertTrue(steps.isEmpty(), "Back stays instant: $steps")
    }

    @Test
    fun aPageWhoseStorageIsBlockedIsShownAgainToo() {
        guard(signedIn, SignedInMarker.Unreadable)
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertFalse(cache.hidden)
        assertTrue(steps.isEmpty())
    }

    @Test
    fun aPageWhoseAccountIsGoneStaysHiddenUntilTheReloadReplacesIt() {
        guard(signedIn, SignedInMarker.Absent)
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertTrue(cache.hidden, "the page is not shown again by the guard")
        assertEquals(1, steps.count { it.startsWith("reload") })
        cache.leave(persisted = false)
        cache.come(persisted = true)
        assertTrue(cache.hidden)
    }

    @Test
    fun aPageWhoseFlagNamesAnotherAccountIsHiddenAndReloadedToo() {
        guard(signedIn, SignedInMarker.User("bob"))
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertTrue(cache.hidden)
        assertEquals(2, steps.size)
    }

    @Test
    fun theSessionIsDroppedFromMemoryBeforeThePageIsLoadedAgainAndWhileItIsHidden() {
        guard(signedIn, SignedInMarker.Absent)
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertEquals(listOf("drop (hidden=true)", "reload (hidden=true)"), steps)
    }

    @Test
    fun aPageThatIsShownWithoutBeingRestoredIsNeverLeftHidden() {
        guard(signedIn, SignedInMarker.User("ann"))
        cache.leave(persisted = true)
        cache.come(persisted = false)
        assertFalse(cache.hidden, "a pageshow that is not from the cache shows the page")
    }

    @Test
    fun aSessionThatCannotBeDroppedStillLoadsThePageAgainAndKeepsItHidden() {
        guard(signedIn, SignedInMarker.Absent, dropSession = { error("an end listener failed") })
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertTrue(cache.hidden, "a page whose account is gone stays hidden when dropping its session fails")
        assertEquals(listOf("reload (hidden=true)"), steps, "the reload is tried all the same")
    }

    @Test
    fun aReloadThatFailsLeavesTheTimeLimitToShowThePage() {
        guard(signedIn, SignedInMarker.Absent, reload = { error("the page cannot be loaded again") })
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertTrue(cache.hidden, "the page stays hidden when the reload fails")
        assertEquals(listOf("drop (hidden=true)"), steps)
        cache.timePasses()
        assertFalse(cache.hidden, "the time limit shows it, so it does not stay blank")
    }

    @Test
    fun anErrorWhileReadingTheFlagOfAPageTheGuardHidFailsClosed() {
        PageCacheGuard({ signedIn }, { error("storage went away") }, { steps += "drop" }, { steps += "reload" }, cache)
            .start()
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertTrue(cache.hidden, "a page that cannot be verified stays hidden")
        assertEquals(listOf("drop", "reload"), steps, "and takes the account-gone path")
        cache.timePasses()
        assertFalse(cache.hidden, "only the time limit shows it, so it does not stay blank")
    }

    @Test
    fun anErrorWhileReadingTheSessionOfAPageTheGuardHidFailsClosed() {
        var broken = false
        PageCacheGuard(
            { if (broken) error("the session cannot be read") else signedIn },
            { SignedInMarker.User("ann") },
            { steps += "drop" },
            { steps += "reload" },
            cache,
        ).start()
        cache.leave(persisted = true)
        broken = true
        cache.come(persisted = true)
        assertTrue(cache.hidden, "a page whose session cannot be read stays hidden")
        assertEquals(listOf("drop", "reload"), steps)
    }

    @Test
    fun anErrorWhileCheckingAHiddenPageThatBecomesVisibleFailsClosedToo() {
        PageCacheGuard({ signedIn }, { error("storage went away") }, { steps += "drop" }, { steps += "reload" }, cache)
            .start()
        cache.leave(persisted = true)
        cache.resume()
        assertTrue(cache.hidden)
        assertEquals(listOf("drop", "reload"), steps)
    }

    @Test
    fun anErrorWhileCheckingAPageTheGuardDidNotHideLeavesItAlone() {
        PageCacheGuard({ error("the session cannot be read") }, { error("no flag") }, { steps += "drop" }, {
            steps += "reload"
        }, cache).start()
        cache.come(persisted = true)
        cache.resume()
        assertEquals(0, cache.changes, "a page that was never hidden is neither hidden nor shown by the guard")
        assertTrue(steps.isEmpty(), "and is neither dropped nor reloaded: $steps")
    }

    @Test
    fun aHiddenPageWithNoPageshowIsShownWhenItBecomesVisibleAndItsAccountMatches() {
        guard(signedIn, SignedInMarker.User("ann"))
        cache.leave(persisted = true)
        assertTrue(cache.hidden)
        cache.resume()
        assertFalse(cache.hidden, "a browser that sent no pageshow must not leave the page blank")
        assertTrue(steps.isEmpty())
    }

    @Test
    fun aHiddenPageWithNoPageshowIsLoadedAgainWhenItBecomesVisibleAndItsAccountIsGone() {
        guard(signedIn, SignedInMarker.Absent)
        cache.leave(persisted = true)
        cache.resume()
        assertTrue(cache.hidden)
        assertEquals(listOf("drop (hidden=true)", "reload (hidden=true)"), steps)
    }

    @Test
    fun aReloadThatIsAlreadyPendingIsNotStartedAgainWhenThePageBecomesVisible() {
        guard(signedIn, SignedInMarker.Absent)
        cache.leave(persisted = true)
        cache.come(persisted = true)
        cache.resume()
        cache.resume()
        cache.come(persisted = true)
        assertEquals(2, steps.size, "one drop and one reload in all: $steps")
        assertTrue(cache.hidden)
    }

    @Test
    fun aPageTheGuardDidNotHideIsLeftAloneWhenItBecomesVisible() {
        guard(signedIn, SignedInMarker.Absent)
        cache.resume()
        assertEquals(0, cache.changes)
        assertTrue(steps.isEmpty(), "a page that was never hidden is not checked here: $steps")
    }

    @Test
    fun aReloadThatNeverReplacesThePageShowsItAfterAWhile() {
        guard(signedIn, SignedInMarker.Absent)
        cache.leave(persisted = true)
        cache.come(persisted = true)
        assertTrue(cache.hidden)
        cache.timePasses()
        assertFalse(cache.hidden, "the page was shown again when the reload did not come")
    }

    @Test
    fun stoppingTheGuardShowsAPageItHid() {
        val stop = guard(signedIn, SignedInMarker.User("ann"))
        cache.leave(persisted = true)
        stop()
        assertFalse(cache.hidden)
        assertEquals(0, cache.listening, "no listener of any kind is left")
    }

    private fun pageApp(
        authorized: MutableList<String>,
        extraModules: List<Module> = emptyList(),
        reloads: () -> Unit,
    ): BraindanceWeb =
        app(
            pageCache = cache,
            reloadPage = reloads,
            signedInMarker = BrowserTokenStore::signedInMarker,
            extraModules = extraModules,
        ) { request ->
            request.headers[HttpHeaders.Authorization]?.let { authorized += request.url.encodedPath }
            when (request.url.encodedPath) {
                "/v1/auth/password" ->
                    json("""{"access_token":"a","expires_in":900,"session_id":"s","user_id":"ann"}""")
                "/v1/auth/refresh" -> failure(HttpStatusCode.Unauthorized)
                "/v1/me" ->
                    json(
                        """{"id":"ann","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                            """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}""",
                    )
                "/v1/me/sessions", "/v1/me/passkeys" -> json("[]")
                else -> json("{}")
            }
        }

    private fun TestScope.signIn(app: BraindanceWeb) {
        val screen = app.openSignIn(null).alsoDisposeLater { dispose() }
        screen.setEmail("ann@example.com")
        screen.continueWithEmail()
        screen.signIn("a password")
        advanceUntilIdle()
    }

    @Test
    fun restoringTheRealPageAfterAnotherAccountSignedInHidesItDropsTheSessionAndLoadsItAgain() =
        runFacadeTest {
            var reloads = 0
            val authorized = mutableListOf<String>()
            val app = pageApp(authorized) { reloads += 1 }
            signIn(app)
            assertEquals("ann", window.localStorage.getItem(SIGNED_IN_KEY))

            cache.leave(persisted = true)
            assertTrue(cache.hidden)
            cache.come(persisted = true)
            assertFalse(cache.hidden, "the flag still names the account: Back is instant")
            assertEquals(0, reloads)

            cache.leave(persisted = true)
            // Another account signed in on another page, so the flag names it now.
            window.localStorage.setItem(SIGNED_IN_KEY, "bob")
            authorized.clear()
            cache.come(persisted = true)
            assertTrue(cache.hidden, "the page stays hidden while it is loaded again")
            assertEquals(1, reloads)
            advanceUntilIdle()
            val view = app.openLibrary(LibrarySection.All).alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertEquals(LibraryAccountKind.SignedOut, view.state.get().account, "nothing of the account is left")
            assertTrue(authorized.isEmpty(), "no request carried the old token after the restore: $authorized")
            assertEquals("bob", window.localStorage.getItem(SIGNED_IN_KEY), "the other account's flag is left alone")
        }

    @Test
    fun droppingTheSessionOfARestoredPageReachesTheEndListenersAndEmptiesTheAccountCache() =
        runFacadeTest {
            var ended = 0
            var accountCache: AccountCache? = null
            val probe =
                module {
                    single<SessionEndListener> {
                        accountCache = get<AccountCache>()
                        SessionEndListener { ended += 1 }
                    }
                }
            val app = pageApp(mutableListOf(), listOf(probe)) {}
            signIn(app)
            val account = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            val filled = accountCache?.snapshot?.value != null
            assertTrue(filled, "the account page filled the cache: ${account.state.get()}")
            val endedBefore = ended
            cache.leave(persisted = true)
            window.localStorage.setItem(SIGNED_IN_KEY, "bob")
            cache.come(persisted = true)
            assertTrue(ended > endedBefore, "the session-end listeners were told")
            assertNull(accountCache?.snapshot?.value, "the previous account's details are gone from memory")
        }

    @Test
    fun aGuestPageRestoredFromTheCacheIsNeverHiddenOrLoadedAgain() =
        runFacadeTest {
            var reloads = 0
            pageApp(mutableListOf()) { reloads += 1 }
            advanceUntilIdle()
            window.localStorage.setItem(SIGNED_IN_KEY, "someone")
            cache.leave(persisted = true)
            cache.come(persisted = true)
            assertEquals(0, reloads)
            assertEquals(0, cache.changes)
        }

    @Test
    fun closingThePageStopsTheGuard() =
        runFacadeTest {
            // Made here, not by app(), which closes what it makes at the end of the test.
            val app = createBraindance(testConfig(), WebServices(pageCache = cache), null)
            assertTrue(cache.listening > 0)
            app.close()
            assertEquals(0, cache.listening, "a closed page no longer watches the cache")
        }
}
