// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The passkeys this device is known to hold: who they belong to, how they are checked, and what ends them. */
class DevicePasskeysSessionTest : ViewModelTest() {
    @Test
    fun aPasskeyMadeHereIsRememberedForTheSignedInUserAndNeverSentToTheBackend() =
        runTest(dispatcher) {
            val setup = setup()

            val added = setup.repository.addPasskey({ "{}" }, name = null)

            assertEquals("new-1", (added as AuthResult.Success).value.id)
            assertEquals(listOf("new-1"), setup.repository.devicePasskeyIds())
            assertEquals(listOf("new-1"), setup.store.session?.passkeyIds)
            setup.repository.refreshAccount()
            assertEquals(emptyList(), setup.bodies.filter { "new-1" in it }, "no request carries the remembered ID")
        }

    @Test
    fun aFailedVerifyRemembersNothing() =
        runTest(dispatcher) {
            val setup = setup(verifyStatus = HttpStatusCode.BadRequest)

            val added = setup.repository.addPasskey({ "{}" }, name = null)

            assertIs<AuthResult.Failure>(added)
            assertEquals(emptyList(), setup.repository.devicePasskeyIds())
            assertEquals(emptyList(), setup.store.session?.passkeyIds)
        }

    @Test
    fun theIdsBelongToTheSessionsUserOnly() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("a"))

            assertEquals(listOf("a"), setup.session.devicePasskeyIds("u"))
            assertEquals(emptyList(), setup.session.devicePasskeyIds("someone-else"))
            setup.session.updateDevicePasskeys("someone-else") { it + "evil" }
            assertEquals(listOf("a"), setup.store.session?.passkeyIds, "another user's change is ignored")
        }

    @Test
    fun theCapDropsTheOldest() =
        runTest(dispatcher) {
            val setup = setup()

            setup.repository.rememberDevicePasskeys((1..25).map { "p$it" })

            val ids = setup.repository.devicePasskeyIds()
            assertEquals(20, ids.size)
            assertEquals("p6", ids.first())
        }

    @Test
    fun storedIdsAreCheckedWhenTheSessionIsRestored() =
        runTest(dispatcher) {
            val store = MemoryTokenStore()
            store.session =
                StoredSession("u", "r", "a", NOW + 900, passkeyIds = listOf("good", "bad id", "x".repeat(500), "good"))
            val client = mockBackendClient(dispatcher) { respondJson("{}") }
            val session = SessionManager(AuthRemote(client), store, clock = FixedClock(Instant.fromEpochSeconds(NOW)))

            session.restore()

            assertEquals(listOf("good"), session.devicePasskeyIds("u"))
        }

    @Test
    fun aSuccessfulListReadDropsIdsTheAccountNoLongerHasAndAFailedOneDropsNothing() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1", "gone"))

            setup.passkeysStatus = HttpStatusCode.ServiceUnavailable
            setup.repository.refreshAccount()
            assertEquals(listOf("p1", "gone"), setup.repository.devicePasskeyIds(), "a failed read prunes nothing")

            setup.passkeysStatus = HttpStatusCode.OK
            setup.repository.refreshAccount()
            assertEquals(emptyList(), setup.repository.devicePasskeyIds(), "p1 is listed but 'gone' is not")
        }

    @Test
    fun aRememberedPasskeyRemovedFromAnotherDeviceOffersAddingAgain() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1", "removed-elsewhere"))

            setup.repository.refreshAccount()

            assertEquals(emptyList(), setup.repository.devicePasskeyIds(), "one is gone, so the hint is dropped")
            assertEquals(emptyList(), setup.store.session?.passkeyIds)
        }

    @Test
    fun everyRememberedPasskeyStillListedKeepsTheHint() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1"))

            setup.repository.refreshAccount()

            assertEquals(listOf("p1"), setup.repository.devicePasskeyIds())
        }

    @Test
    fun aFailedPasskeysReadWithNoEarlierListIsMarkedUnread() =
        runTest(dispatcher) {
            val setup = setup()
            setup.passkeysStatus = HttpStatusCode.ServiceUnavailable

            val read = (setup.repository.refreshAccount() as AuthResult.Success).value

            assertEquals(true, read.passkeysUnread)

            setup.passkeysStatus = HttpStatusCode.OK
            setup.repository.refreshAccount()
            setup.passkeysStatus = HttpStatusCode.ServiceUnavailable
            val again = (setup.repository.refreshAccount() as AuthResult.Success).value
            assertEquals(false, again.passkeysUnread, "an earlier list is kept instead")
            assertEquals(listOf("p1"), again.passkeys.map { it.id })
        }

    @Test
    fun removingARememberedPasskeyOffersAddingAgain() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1", "p2"))

            setup.repository.removePasskey("p1")

            assertEquals(emptyList(), setup.repository.devicePasskeyIds())
        }

    @Test
    fun removingAnotherPasskeyKeepsTheHint() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1"))

            setup.repository.removePasskey("other")

            assertEquals(listOf("p1"), setup.repository.devicePasskeyIds())
        }

    @Test
    fun everyEndOfTheSessionForgetsThem() =
        runTest(dispatcher) {
            suspend fun remembered(): Setup = setup().also { it.repository.rememberDevicePasskeys(listOf("p1")) }

            remembered().also {
                it.repository.signOut()
                // What stays is the record of the revoke, which is no session and holds no passkey ID.
                assertNull(it.store.session?.takeIf { stored -> stored.revokeSince == null }, "sign-out")
                assertEquals(
                    emptyList(),
                    it.store.session
                        ?.passkeyIds
                        .orEmpty(),
                    "sign-out",
                )
            }
            remembered().also {
                it.repository.signOutEverywhere()
                assertNull(it.store.session, "sign-out everywhere")
            }
            remembered().also {
                it.repository.deleteAccount()
                assertNull(it.store.session, "account deletion")
            }
            remembered().also {
                it.refreshRefused = true
                it.clock.now += ONE_HOUR
                it.repository.prepareSession()
                assertNull(it.store.session, "a refused refresh")
            }
            remembered().also {
                it.session.signedIn(TokenResponse("a", 900, "r", "s", "other-user"))
                assertEquals(emptyList(), it.store.session?.passkeyIds, "another user signing in")
                assertEquals(emptyList(), it.repository.devicePasskeyIds())
            }
        }

    @Test
    fun theIdsSurviveARefreshOfTheSameUser() =
        runTest(dispatcher) {
            val setup = setup()
            setup.repository.rememberDevicePasskeys(listOf("p1"))

            setup.clock.now += ONE_HOUR
            setup.repository.prepareSession()

            assertEquals(listOf("p1"), setup.store.session?.passkeyIds)
        }

    @Test
    fun aFailedPasskeysOrDevicesReadIsNeverCachedAsEmpty() =
        runTest(dispatcher) {
            val setup = setup()
            setup.passkeysStatus = HttpStatusCode.ServiceUnavailable

            val first = setup.repository.refreshAccount()

            assertIs<AuthResult.Success<AccountSnapshot>>(first)
            assertNull(setup.cache.snapshot.value, "an incomplete read is not cached")

            setup.passkeysStatus = HttpStatusCode.OK
            setup.repository.refreshAccount()
            val cached = setup.cache.snapshot.value
            assertEquals(listOf("p1"), cached?.passkeys?.map { it.id })

            setup.passkeysStatus = HttpStatusCode.ServiceUnavailable
            setup.sessionsStatus = HttpStatusCode.ServiceUnavailable
            val partial = setup.repository.refreshAccount() as AuthResult.Success
            assertEquals(listOf("p1"), partial.value.passkeys.map { it.id }, "the last lists stay")
            assertEquals(cached, setup.cache.snapshot.value, "and the cache keeps what it had")
        }

    private class Setup(
        val repository: AuthRepository,
        val session: SessionManager,
        val cache: AccountCache,
        val store: MemoryTokenStore,
        val clock: FixedClock,
    ) {
        val bodies = mutableListOf<String>()
        var passkeysStatus: HttpStatusCode = HttpStatusCode.OK
        var sessionsStatus: HttpStatusCode = HttpStatusCode.OK
        var refreshRefused = false
    }

    private suspend fun TestScope.setup(verifyStatus: HttpStatusCode = HttpStatusCode.Created): Setup {
        lateinit var holder: Setup
        val store = MemoryTokenStore()
        lateinit var session: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val path = request.url.encodedPath
                holder.bodies += (request.body as? TextContent)?.text.orEmpty()
                when {
                    path == "/v1/auth/refresh" ->
                        if (holder.refreshRefused) {
                            respondJson(ERROR_UNAUTHORIZED, HttpStatusCode.Unauthorized)
                        } else {
                            respondJson(TOKENS)
                        }
                    path == "/v1/auth/logout" || path == "/v1/auth/logout-all" ->
                        respondJson("", HttpStatusCode.NoContent)
                    path == "/v1/me" && request.method == HttpMethod.Delete ->
                        respondJson(DELETED, HttpStatusCode.Accepted)
                    path == "/v1/me" -> respondJson(ME)
                    path == "/v1/me/sessions" -> answer("[]", holder.sessionsStatus)
                    path == "/v1/me/passkeys" -> answer(PASSKEYS, holder.passkeysStatus)
                    path == "/v1/me/passkeys/register/options" -> respondJson(PASSKEY_OPTIONS)
                    path == "/v1/me/passkeys/register/verify" ->
                        if (verifyStatus == HttpStatusCode.Created) {
                            respondJson(NEW_PASSKEY, verifyStatus)
                        } else {
                            respondJson(ERROR_BAD, verifyStatus)
                        }
                    request.method == HttpMethod.Delete -> respondJson("", HttpStatusCode.NoContent)
                    else -> respondJson(ERROR_NOT_FOUND, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        val clock = FixedClock(Instant.fromEpochSeconds(NOW))
        val cache = AccountCache()
        session = SessionManager(remote, store, clock = clock, onEnded = cache::clear)
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        val repository = AuthRepository(remote, session, DeviceName { null }, cache, clock, analytics = noAnalytics)
        holder = Setup(repository, session, cache, store, clock)
        return holder
    }

    private fun MockRequestHandleScope.answer(
        body: String,
        status: HttpStatusCode,
    ) = if (status == HttpStatusCode.OK) respondJson(body) else respondJson(ERROR_UNAVAILABLE, status)

    private companion object {
        val ONE_HOUR = 1.hours
        const val DELETED = """{"erase_after":"2027-01-01T00:00:00Z"}"""
        const val NOW = 1_800_000_000L
        const val TOKENS =
            """{"access_token":"a2","expires_in":900,"refresh_token":"r2","session_id":"s","user_id":"u"}"""
        const val ME =
            """{"id":"u","display_name":"Ann","created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":1}}"""
        const val PASSKEYS = """[{"id":"p1","name":"Phone","created_at":"2026-12-01T00:00:00Z"}]"""
        const val NEW_PASSKEY = """{"id":"new-1","name":"Chrome on macOS","created_at":"2026-12-05T00:00:00Z"}"""
        const val PASSKEY_OPTIONS = """{"request_id":"r","public_key":{"challenge":"AAAA"}}"""
        const val ERROR_UNAUTHORIZED = """{"error":{"code":"unauthorized","message":"m","request_id":"x"}}"""
        const val ERROR_UNAVAILABLE = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""
        const val ERROR_BAD = """{"error":{"code":"passkey_rejected","message":"m","request_id":"x"}}"""
        const val ERROR_NOT_FOUND = """{"error":{"code":"not_found","message":"m","request_id":"x"}}"""
    }
}
