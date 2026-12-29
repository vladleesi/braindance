// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class AccountCacheTest : ViewModelTest() {
    @Test
    fun theAccountReadIsCachedForTheSignedInUserOnly() =
        runTest(dispatcher) {
            val setup = setup()
            assertNull(setup.repository.cachedAccount(), "nothing was read yet")

            val read = assertIs<AuthResult.Success<AccountSnapshot>>(setup.repository.refreshAccount())

            assertEquals(
                "Ann",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
            assertEquals(read.value, setup.repository.accountSnapshot.value)
            setup.cache.put(read.value.copy(account = read.value.account.copy(id = "someone-else")))
            assertNull(setup.repository.cachedAccount(), "a snapshot of another user is never offered")
        }

    @Test
    fun endingTheSessionEmptiesTheCache() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()
            assertNotNull(setup.repository.cachedAccount())

            setup.session.signedOut()

            assertNull(setup.cache.snapshot.value)
        }

    @Test
    fun signingInAgainStartsWithAnEmptyCache() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()

            setup.session.signedIn(TokenResponse("a", 900, "r", "s", "other-user"))

            assertNull(setup.cache.snapshot.value, "the last person's account must not show for the next")
            assertNull(setup.repository.cachedAccount())
        }

    @Test
    fun aReadThatFinishesAfterSigningOutDoesNotRefillTheCache() =
        runTest(dispatcher) {
            val setup = setup(onAccountRequest = { it.session.signedOut() })

            setup.repository.refreshAccount()

            assertNull(setup.cache.snapshot.value, "the person signed out while the read was in flight")
            assertEquals(AuthState.SignedOut, setup.repository.state.value)
        }

    @Test
    fun theNameIsRememberedOnTheSessionAndSurvivesARefresh() =
        runTest(dispatcher) {
            val setup = setup(accessExpiresIn = 0)

            assertEquals("Ann", (setup.repository.refreshAccount() as AuthResult.Success).value.account.name)
            assertEquals(AuthState.SignedIn("u", "Ann"), setup.repository.state.value)
            assertEquals("Ann", setup.store.session?.label)

            // The next request refreshes the expired access token. The name stays for the same user.
            setup.repository.refreshAccount()
            assertEquals("Ann", setup.store.session?.label)
        }

    @Test
    fun aNameIsNeverRememberedForAnotherUser() =
        runTest(dispatcher) {
            val setup = setup()

            setup.session.rememberLabel("someone-else", "Mallory")

            assertNull(setup.store.session?.label)
            assertEquals(AuthState.SignedIn("u"), setup.repository.state.value)
        }

    @Test
    fun theRememberedNameGoesWithTheSession() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()
            assertEquals("Ann", setup.store.session?.label)

            setup.session.signedOut()

            assertNull(setup.store.session)
            assertEquals(AuthState.SignedOut, setup.repository.state.value)
        }

    @Test
    fun aFreshEnoughCachedReadIsReusedAndAnOldOneIsNot() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()
            val requests = setup.calls.size

            setup.repository.refreshAccount(maxAge = 30.seconds)
            assertEquals(requests, setup.calls.size, "reused: no request")

            setup.clock.now += 5.minutes
            setup.repository.refreshAccount(maxAge = 30.seconds)
            assertTrue(setup.calls.size > requests, "too old: read again")

            val again = setup.calls.size
            setup.repository.refreshAccount()
            assertTrue(setup.calls.size > again, "without a max age it always reads")
        }

    @Test
    fun aFailedReadKeepsWhatWasCachedAndReportsTheProblem() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()
            setup.accountStatus = HttpStatusCode.ServiceUnavailable

            val failed = setup.repository.refreshAccount()

            assertIs<AuthResult.Failure>(failed)
            assertEquals(
                "Ann",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
        }

    @Test
    fun aPasskeyKnowsWhetherItIsSyncedOrASecurityKey() =
        runTest(dispatcher) {
            val setup = setup()

            val passkeys =
                (setup.repository.refreshAccount() as AuthResult.Success).value.passkeys.associateBy {
                    it.id
                }

            assertTrue(passkeys.getValue("synced").synced)
            assertTrue(!passkeys.getValue("synced").securityKey)
            assertTrue(passkeys.getValue("key").securityKey)
            assertTrue(!passkeys.getValue("old").synced, "a response without the new fields still reads")
            assertTrue(!passkeys.getValue("old").securityKey)
        }

    @Test
    fun theSignUpNameIsNeverTheAccountsNameAndAProfileNameLeadsTheUsername() =
        runTest(dispatcher) {
            val setup = setup()
            val read = (setup.repository.refreshAccount() as AuthResult.Success).value.account
            assertEquals("Ann", read.name, "the profile's display name, not Signup Name")

            setup.me = meWith(profileName = "null")
            assertEquals("ann_plays", (setup.repository.refreshAccount() as AuthResult.Success).value.account.name)
            assertEquals("ann_plays", setup.store.session?.label, "the remembered name follows")

            setup.me = meWith(profileName = "\" \"")
            assertEquals(
                "ann_plays",
                (setup.repository.refreshAccount() as AuthResult.Success).value.account.name,
                "a blank display name counts as none",
            )

            setup.me = meWith(profileName = "null", handle = "null")
            val bare = (setup.repository.refreshAccount() as AuthResult.Success).value.account
            assertNull(bare.name, "the sign-up name is not a fallback, even when it is the only name")
            assertNull(bare.displayLabel())
            assertNull(setup.store.session?.label)
        }

    @Test
    fun anAnswerWithoutTheProfileFieldsStillReadsAndShowsTheAddress() =
        runTest(dispatcher) {
            val setup = setup()
            setup.me = ME_WITHOUT_PROFILE_FIELDS

            val account = (setup.repository.refreshAccount() as AuthResult.Success).value.account

            assertNull(account.name)
            assertEquals("ann@example.com", account.displayLabel())
            assertEquals("ann@example.com", setup.store.session?.label)
        }

    @Test
    fun aSavedProfileChangesTheNameAtOnceWithoutReadingTheAccount() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()
            val requests = setup.calls.size

            assertIs<AuthResult.Success<Unit>>(setup.repository.profileSaved("u", "Annie", "ann_plays"))

            assertEquals(
                "Annie",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
            assertEquals(AuthState.SignedIn("u", "Annie"), setup.repository.state.value)
            assertEquals("Annie", setup.store.session?.label)
            assertEquals(requests, setup.calls.size, "no request")

            setup.repository.profileSaved("u", null, "ann_plays")
            assertEquals(
                "ann_plays",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
                "a cleared name shows the username",
            )
            assertEquals("ann_plays", setup.store.session?.label)
            setup.repository.profileSaved("u", "  ", "ann_plays")
            assertEquals(
                "ann_plays",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
                "a blank name is none",
            )
        }

    @Test
    fun aSaveThatLeavesNoNameChangesNothing() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()

            assertIs<AuthResult.Success<Unit>>(setup.repository.profileSaved("u", null, null))
            assertIs<AuthResult.Success<Unit>>(setup.repository.profileSaved("u", " ", " "))

            assertEquals(
                "Ann",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
            assertEquals("Ann", setup.store.session?.label)
            setup.me = meWith(profileName = "\"Elsewhere\"")
            assertEquals("Elsewhere", (setup.repository.refreshAccount() as AuthResult.Success).value.account.name)
        }

    @Test
    fun aReadThatBeganBeforeASaveDoesNotBringTheOldNameBackAndTheNextReadIsTrusted() =
        runTest(dispatcher) {
            var saveDuringRead = false
            val setup =
                setup(
                    onAccountRequest = {
                        if (saveDuringRead) {
                            saveDuringRead = false
                            it.repository.profileSaved("u", "Annie", "ann_plays")
                        }
                    },
                )
            setup.repository.refreshAccount()

            saveDuringRead = true
            val late = (setup.repository.refreshAccount() as AuthResult.Success).value
            assertEquals("Annie", late.account.name, "the backend answered Ann before the save")
            assertEquals(
                "Annie",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
            assertEquals(AuthState.SignedIn("u", "Annie"), setup.repository.state.value)
            assertEquals("Annie", setup.store.session?.label)

            setup.me = meWith(profileName = "\"Elsewhere\"")
            val next = (setup.repository.refreshAccount() as AuthResult.Success).value
            assertEquals("Elsewhere", next.account.name, "a read that began after the save is believed")
            assertEquals("Elsewhere", setup.store.session?.label)
        }

    @Test
    fun aSaveForAnotherAccountChangesNothingForTheOneSignedIn() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()

            assertIs<AuthResult.Success<Unit>>(setup.repository.profileSaved("someone-else", "Mallory", "mallory"))

            assertEquals(
                "Ann",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
            assertEquals(AuthState.SignedIn("u", "Ann"), setup.repository.state.value)
            assertEquals("Ann", setup.store.session?.label)
            setup.me = meWith(profileName = "\"Elsewhere\"")
            assertEquals(
                "Elsewhere",
                (setup.repository.refreshAccount() as AuthResult.Success).value.account.name,
                "the other account's name is not remembered for this one",
            )
        }

    @Test
    fun aSaveAnsweredAfterAnotherAccountSignedInChangesNothingForIt() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.refreshAccount()
            setup.session.signedIn(TokenResponse("a", 900, "r", "s", "other-user"))

            assertIs<AuthResult.Success<Unit>>(setup.repository.profileSaved("u", "Annie", "ann_plays"))

            assertNull(setup.cache.snapshot.value)
            assertEquals(AuthState.SignedIn("other-user"), setup.repository.state.value)
            assertNull(setup.store.session?.label)
        }

    @Test
    fun aSaveWithNoCachedAccountStillChangesTheRememberedName() =
        runTest(dispatcher) {
            val setup = setup()
            assertNull(setup.repository.cachedAccount())

            setup.repository.profileSaved("u", "Annie", "ann_plays")

            assertEquals(AuthState.SignedIn("u", "Annie"), setup.repository.state.value)
            assertEquals("Annie", setup.store.session?.label)
            assertNull(setup.repository.cachedAccount(), "nothing is invented for the cache")
        }

    @Test
    fun aSessionStoreThatRefusesTheWriteStillShowsTheNewNameFromTheCache() =
        runTest(dispatcher) {
            val store = FailingTokenStore(failure = null)
            val setup = setup(store = store)
            setup.repository.refreshAccount()
            store.failure = IllegalStateException("Keychain write failed")

            val saved = setup.repository.profileSaved("u", "Annie", "ann_plays")

            assertIs<AuthResult.Failure>(saved, "the failure is reported to the caller, which ignores it")
            assertEquals(
                "Annie",
                setup.repository
                    .cachedAccount()
                    ?.account
                    ?.name,
            )
            assertEquals("Ann", store.session?.label, "the refused write left the store as it was")
        }

    @Test
    fun aReadWithoutItsPasskeysStillReplacesTheNameOfTheAccountKeptFromBefore() =
        runTest(dispatcher) {
            val setup = setup()
            val before = (setup.repository.refreshAccount() as AuthResult.Success).value
            setup.passkeysStatus = HttpStatusCode.ServiceUnavailable
            setup.me = meWith(profileName = "\"Elsewhere\"")

            setup.repository.refreshAccount()

            assertEquals(before.copy(account = before.account.copy(name = "Elsewhere")), setup.cache.snapshot.value)
            assertEquals(AuthState.SignedIn("u", "Elsewhere"), setup.repository.state.value)
        }

    private class Setup(
        val repository: AuthRepository,
        val session: SessionManager,
        val cache: AccountCache,
        val store: MemoryTokenStore,
        val clock: FixedClock,
    ) {
        val calls = mutableListOf<String>()
        var accountStatus: HttpStatusCode = HttpStatusCode.OK
        var passkeysStatus: HttpStatusCode = HttpStatusCode.OK
        var me: String = ME
    }

    private suspend fun TestScope.setup(
        accessExpiresIn: Long = 900,
        onAccountRequest: suspend (Setup) -> Unit = {},
        store: MemoryTokenStore = MemoryTokenStore(),
    ): Setup {
        lateinit var holder: Setup
        lateinit var session: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                holder.calls += "${request.method.value} $path"
                when (path) {
                    "/v1/auth/refresh" -> respondJson(TOKENS)
                    "/v1/me" -> {
                        onAccountRequest(holder)
                        if (holder.accountStatus == HttpStatusCode.OK) {
                            respondJson(holder.me)
                        } else {
                            respondJson(ERROR_UNAVAILABLE, holder.accountStatus)
                        }
                    }
                    "/v1/me/sessions" -> respondJson("[]")
                    "/v1/me/passkeys" ->
                        if (holder.passkeysStatus == HttpStatusCode.OK) {
                            respondJson(PASSKEYS)
                        } else {
                            respondJson(ERROR_UNAVAILABLE, holder.passkeysStatus)
                        }
                    else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        val clock = FixedClock(Instant.fromEpochSeconds(NOW))
        val cache = AccountCache()
        session = SessionManager(remote, store, clock = clock, onEnded = cache::clear)
        session.signedIn(TokenResponse("a", accessExpiresIn, "r", "s", "u"))
        val repository = AuthRepository(remote, session, DeviceName { null }, cache, clock, analytics = noAnalytics)
        holder = Setup(repository, session, cache, store, clock)
        return holder
    }

    private companion object {
        const val NOW = 1_800_000_000L
        const val TOKENS =
            """{"access_token":"a2","expires_in":900,"refresh_token":"r2","session_id":"s","user_id":"u"}"""
        const val ME =
            """{"id":"u","display_name":"Signup Name","profile_name":"Ann","handle":"ann_plays",""" +
                """"created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":3}}"""
        const val ME_WITHOUT_PROFILE_FIELDS =
            """{"id":"u","display_name":"Signup Name","created_at":"2026-12-01T00:00:00Z","identities":""" +
                """[{"id":"i","provider":"email","email":"ann@example.com","linked_at":"2026-12-01T00:00:00Z"}],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":3}}"""

        /** [profileName] and [handle] are JSON values: `null` or a quoted string. */
        fun meWith(
            profileName: String,
            handle: String = "\"ann_plays\"",
        ) = """{"id":"u","display_name":"Signup Name","profile_name":$profileName,"handle":$handle,""" +
            """"created_at":"2026-12-01T00:00:00Z","identities":[],""" +
            """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":3}}"""

        const val PASSKEYS =
            """[{"id":"synced","name":"Chrome on macOS","created_at":"2026-12-01T00:00:00Z","backed_up":true},""" +
                """{"id":"key","name":"Security key","created_at":"2026-12-02T00:00:00Z","security_key":true},""" +
                """{"id":"old","name":"Passkey","created_at":"2026-11-01T00:00:00Z"}]"""
        const val ERROR_UNAVAILABLE = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""
        const val ERROR_NOT_FOUND = """{"error":{"code":"not_found","message":"m","request_id":"x"}}"""
    }
}
