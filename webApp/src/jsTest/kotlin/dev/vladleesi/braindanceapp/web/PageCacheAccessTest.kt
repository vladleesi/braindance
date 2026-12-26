// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AccountCache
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SIGNED_IN_KEY = "braindance.signedIn"

/**
 * What the page's back and forward cache guard (TypeScript, with its own tests) asks Kotlin: who is signed in, what
 * the browser's flag says, and to forget the session in memory.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PageCacheAccessTest : FacadeTest() {
    private fun pageApp(
        authorized: MutableList<String>,
        extraModules: List<Module> = emptyList(),
    ): BraindanceWeb =
        app(signedInMarker = BrowserTokenStore::signedInMarker, extraModules = extraModules) { request ->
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
    fun theSignedInUserFollowsSignInAndSignOutAndIsNullForAGuest() =
        runFacadeTest {
            val app = pageApp(mutableListOf())
            advanceUntilIdle()
            assertNull(app.pageCache.signedInUserId(), "a guest has no account")

            signIn(app)
            assertEquals("ann", app.pageCache.signedInUserId())

            app.session.signOut()
            advanceUntilIdle()
            assertNull(app.pageCache.signedInUserId(), "nor does a browser that signed out")
        }

    @Test
    fun theStoredAccountSaysNoneUserOrUnreadable() =
        runFacadeTest {
            val app = pageApp(mutableListOf())
            window.localStorage.removeItem(SIGNED_IN_KEY)
            assertEquals(StoredAccountKind.None, app.pageCache.storedAccount().kind)
            assertNull(app.pageCache.storedAccount().userId)

            window.localStorage.setItem(SIGNED_IN_KEY, "bob")
            assertEquals(StoredAccountKind.User, app.pageCache.storedAccount().kind)
            assertEquals("bob", app.pageCache.storedAccount().userId)

            val unreadable =
                app(signedInMarker = { SignedInMarker.Unreadable }) { json("{}") }
            assertEquals(StoredAccountKind.Unreadable, unreadable.pageCache.storedAccount().kind)
            assertNull(unreadable.pageCache.storedAccount().userId)
        }

    @Test
    fun droppingTheSessionReachesTheEndListenersEmptiesTheAccountCacheAndSendsNoMoreTokens() =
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
            val authorized = mutableListOf<String>()
            val app = pageApp(authorized, listOf(probe))
            signIn(app)
            val account = app.openAccount().alsoDisposeLater { dispose() }
            advanceUntilIdle()
            assertTrue(
                accountCache?.snapshot?.value != null,
                "the account page filled the cache: ${account.state.get()}",
            )
            val endedBefore = ended

            app.pageCache.dropSession()

            assertTrue(ended > endedBefore, "the session-end listeners were told")
            assertNull(accountCache?.snapshot?.value, "the previous account's details are gone from memory")
            assertNull(app.pageCache.signedInUserId(), "the session is gone from memory")
            assertEquals("ann", window.localStorage.getItem(SIGNED_IN_KEY), "storage is left as it was")
            authorized.clear()
            advanceUntilIdle()
            assertTrue(authorized.isEmpty(), "no request carried the old token after the drop: $authorized")
        }

    @Test
    fun theSessionIsKnownOnceItHasBeenReadAndAGuestIsNotAnUnknownPage() =
        runFacadeTest {
            window.localStorage.removeItem(SIGNED_IN_KEY)
            val app = pageApp(mutableListOf())
            advanceUntilIdle()

            assertTrue(app.pageCache.sessionKnown(), "the read is over and found nobody: a guest")
            assertNull(app.pageCache.signedInUserId())
        }

    @Test
    fun theAccountReplacedListenerHearsEachReplacementOnceAndNeverWhileItIsRegistered() =
        runFacadeTest {
            val requestsBefore = mutableListOf<String>()
            val app = pageApp(requestsBefore)
            signIn(app)
            var heard = 0
            var stateWhenHeard: String? = null

            val remove = app.pageCache.onAccountReplaced { heard += 1 }
            assertEquals(0, heard, "registering tells nobody")
            val removeSecond = app.pageCache.onAccountReplaced { stateWhenHeard = app.pageCache.signedInUserId() }

            // Another tab signed in as bob, so this page's sign-out must not end bob's session.
            window.localStorage.setItem(SIGNED_IN_KEY, "bob")
            app.session.signOut()
            advanceUntilIdle()

            assertEquals(1, heard, "once for the replacement")
            assertEquals("ann", stateWhenHeard, "before the page published that it holds no account")
            assertEquals(0, requestsTo("/v1/auth/logout"), "bob's cookie was not ended by a page showing ann")
            assertEquals("bob", window.localStorage.getItem(SIGNED_IN_KEY))

            remove()
            remove()
            removeSecond()
            removeSecond()
        }

    @Test
    fun aRemovedAccountReplacedListenerHearsNothingMore() =
        runFacadeTest {
            val app = pageApp(mutableListOf())
            signIn(app)
            var heard = 0
            val remove = app.pageCache.onAccountReplaced { heard += 1 }
            remove()

            window.localStorage.setItem(SIGNED_IN_KEY, "bob")
            app.session.signOut()
            advanceUntilIdle()

            assertEquals(0, heard)
        }
}
