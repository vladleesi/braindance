// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AccountReadMaxAge
import dev.vladleesi.braindanceapp.data.auth.AccountSnapshot
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FailingTokenStore
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.LinkedIdentity
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.StoredSession
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.account.AccountLoad
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.account.session
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ProfileAccountViewModelTest : ViewModelTest() {
    @Test
    fun aGuestIsShownWithoutAnyRequest() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val viewModel = ProfileAccountViewModel(repository(calls, stored = null))
            advanceUntilIdle()

            assertEquals(ProfileAccount.Guest, viewModel.account.value)
            assertEquals(emptyList(), calls)
        }

    @Test
    fun aRememberedNameShowsAtOnceAndIsCheckedInTheBackground() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val calls = mutableListOf<String>()
            val viewModel = ProfileAccountViewModel(repository(calls, stored = session(label = "Ann"), gate = gate))
            runCurrent()

            assertEquals(
                ProfileAccount.SignedIn("Ann", resolving = false),
                viewModel.account.value,
                "no wait for the network",
            )
            assertTrue("GET /v1/me" in calls, "the account is read in the background: $calls")

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(ProfileAccount.SignedIn("Ann2"), viewModel.account.value, "the checked name replaces it")
        }

    @Test
    fun withoutAnyNameThePlaceholderShowsOnlyWhileTheRequestRuns() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val viewModel =
                ProfileAccountViewModel(repository(mutableListOf(), stored = session(label = null), gate = gate))
            runCurrent()

            assertEquals(ProfileAccount.SignedIn(name = null, resolving = true), viewModel.account.value)

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(ProfileAccount.SignedIn("Ann2"), viewModel.account.value)
        }

    @Test
    fun whenTheNameCannotBeReadTheCardStopsWaitingAndStaysNeutral() =
        runTest(dispatcher) {
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        meStatus = HttpStatusCode.ServiceUnavailable,
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(name = null, resolving = false), viewModel.account.value)
        }

    @Test
    fun aNameAndAnAddressGiveTheEmailOnceTheAccountIsRead() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val viewModel =
                ProfileAccountViewModel(
                    repository(mutableListOf(), stored = session(label = "Ann"), gate = gate, me = ME_WITH_ADDRESS),
                )
            runCurrent()

            assertEquals(
                ProfileAccount.SignedIn("Ann", resolving = false, email = null),
                viewModel.account.value,
                "the remembered name is all there is before the read",
            )

            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                ProfileAccount.SignedIn("Ann2", resolving = false, email = ADDRESS),
                viewModel.account.value,
            )
        }

    @Test
    fun anAddressWithoutANameIsTheNameAndGivesNoEmail() =
        runTest(dispatcher) {
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        me = meResponse(profileName = null, address = ADDRESS),
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(name = ADDRESS, email = null), viewModel.account.value)
        }

    @Test
    fun aNameThatIsTheAddressGivesNoEmail() =
        runTest(dispatcher) {
            val named =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        me = meResponse(profileName = ADDRESS, address = ADDRESS),
                    ),
                )
            val remembered =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = ADDRESS),
                        me = meResponse(profileName = null, address = ADDRESS),
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(name = ADDRESS, email = null), named.account.value)
            assertEquals(ProfileAccount.SignedIn(name = ADDRESS, email = null), remembered.account.value)
        }

    @Test
    fun theNameIsTheDisplayNameThenTheUsernameThenTheAddressAndAnEmptyAccountIsNeverTheSignUpName() =
        runTest(dispatcher) {
            val cases =
                listOf(
                    meResponse(profileName = "Ann", address = ADDRESS, handle = "ann_plays") to "Ann",
                    meResponse(profileName = null, address = ADDRESS, handle = "ann_plays") to "ann_plays",
                    meResponse(profileName = " ", address = ADDRESS, handle = "ann_plays") to "ann_plays",
                    meResponse(profileName = null, address = ADDRESS, handle = null) to ADDRESS,
                    meResponse(profileName = null, address = null, handle = "ann_plays") to "ann_plays",
                    meResponse(profileName = null, address = null, handle = null) to null,
                )
            for ((me, expected) in cases) {
                val viewModel =
                    ProfileAccountViewModel(repository(mutableListOf(), stored = session(label = null), me = me))
                advanceUntilIdle()

                val shown = viewModel.account.value as ProfileAccount.SignedIn
                assertEquals(expected, shown.name, me)
                assertTrue("Signup Name" != shown.name && "Signup Name" != shown.email, me)
            }
        }

    @Test
    fun theEmailStaysUnderTheNameAndIsLeftOutWhenItIsTheName() =
        runTest(dispatcher) {
            val named =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        me = meResponse(profileName = null, address = ADDRESS, handle = "ann_plays"),
                    ),
                )
            val addressOnly =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        me = meResponse(profileName = null, address = ADDRESS),
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn("ann_plays", email = ADDRESS), named.account.value)
            assertEquals(ProfileAccount.SignedIn(ADDRESS, email = null), addressOnly.account.value)
        }

    @Test
    fun anAnswerWithoutTheProfileFieldsShowsTheAddressAndFailsNothing() =
        runTest(dispatcher) {
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        me = meResponse(profileName = null, address = ADDRESS, profileFields = false),
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(ADDRESS, email = null), viewModel.account.value)
        }

    @Test
    fun theSignUpNameRememberedByAnOlderVersionIsReplacedByTheFirstRead() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = "Signup Name"),
                        gate = gate,
                        me = meResponse(profileName = null, address = ADDRESS, handle = "ann_plays"),
                    ),
                )
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn("ann_plays", email = ADDRESS), viewModel.account.value)
        }

    @Test
    fun aPartialReadKeepsTheNameAndShowsNoEmail() =
        runTest(dispatcher) {
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = "Ann"),
                        me = ME_WITH_ADDRESS,
                        devicesFail = true,
                    ),
                )
            advanceUntilIdle()

            val shown = viewModel.account.value as ProfileAccount.SignedIn
            assertEquals("Ann2", shown.name, "the account's name still comes from the read")
            assertNull(shown.email, "a read without its devices is not kept, so the address is not shown")
        }

    @Test
    fun anotherPersonsReadAccountNeverGivesTheEmail() =
        runTest(dispatcher) {
            val cache = AccountCache()
            cache.put(snapshotOf(userId = "someone-else", address = "other@example.com"))
            val viewModel =
                ProfileAccountViewModel(
                    repository(
                        mutableListOf(),
                        stored = session(label = null),
                        meStatus = HttpStatusCode.ServiceUnavailable,
                        cache = cache,
                    ),
                )
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(name = null, resolving = false, email = null), viewModel.account.value)
        }

    @Test
    fun profileReadsTheWholeAccountSoAccountOpensWithoutAnotherRead() =
        runTest(dispatcher) {
            val calls = mutableListOf<String>()
            val repository = repository(calls, stored = session(label = "Ann"))
            ProfileAccountViewModel(repository)
            advanceUntilIdle()

            assertEquals(
                setOf("GET /v1/me", "GET /v1/me/sessions", "GET /v1/me/passkeys"),
                calls.toSet(),
                "one read of the account, its devices, and its passkeys",
            )
            val viewModel = AccountViewModel(repository)
            assertTrue(viewModel.state.value.load is AccountLoad.Loaded, "Account's first frame is the page")
            val requests = calls.size

            viewModel.load(maxAge = AccountReadMaxAge)
            advanceUntilIdle()
            assertEquals(requests, calls.size, "within the max age there is no second trio")

            viewModel.load()
            advanceUntilIdle()
            assertTrue(calls.size > requests, "Try again and reloads after a change still read")
        }

    /**
     * A session store that cannot be read, as a Keychain is that is locked or that lacks its entitlement, must not end
     * the app (C5-iOS-crash): the view model's own launch is the only thing that reads it here, and nothing catches
     * what a launch throws. The card stays a guest, and the store is read again when it works.
     */
    @Test
    fun aSessionStoreThatCannotBeReadLeavesTheCardAGuestAndDoesNotThrow() =
        runTest(dispatcher) {
            val store = FailingTokenStore()
            val repository = repository(mutableListOf(), stored = session(label = "Ann"), store = store)
            val viewModel = ProfileAccountViewModel(repository)
            advanceUntilIdle()

            assertEquals(ProfileAccount.Guest, viewModel.account.value)
            assertEquals(1, store.reads, "the failed read was the only one")

            store.failure = null
            repository.restore()
            advanceUntilIdle()
            assertEquals(
                ProfileAccount.SignedIn("Ann2"),
                viewModel.account.value,
                "the next read works and the card follows",
            )
        }

    /** An older app remembered the sign-up name. The read has no name to show, and the device refuses to forget it. */
    @Test
    fun aReadWithoutAnyNameHidesTheRememberedOneAlsoWhenTheStoreRefusesTheWrite() =
        runTest(dispatcher) {
            val store = FailingTokenStore(failure = null)
            val gate = CompletableDeferred<Unit>()
            val nameless = meResponse(profileName = null, address = null)
            val repository =
                repository(mutableListOf(), stored = session("Signup Name"), gate = gate, store = store, me = nameless)
            val viewModel = ProfileAccountViewModel(repository)
            // Not advanceUntilIdle: it would also pass the waiting request's timeout.
            runCurrent()
            assertEquals("Signup Name", (viewModel.account.value as ProfileAccount.SignedIn).name, "until the read")

            store.failure = IllegalStateException("Keychain write failed")
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ProfileAccount.SignedIn(name = null), viewModel.account.value)
            assertEquals("Signup Name", store.session?.label, "the refused write left the store as it was")
        }

    private fun session(label: String?) = StoredSession("u", "r", "a", NOW + 900, label)

    private suspend fun TestScope.repository(
        calls: MutableList<String>,
        stored: StoredSession?,
        gate: CompletableDeferred<Unit>? = null,
        meStatus: HttpStatusCode = HttpStatusCode.OK,
        store: MemoryTokenStore = MemoryTokenStore(),
        me: String = ME,
        devicesFail: Boolean = false,
        cache: AccountCache = AccountCache(),
    ): AuthRepository {
        lateinit var session: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                calls += "${request.method.value} ${request.url.encodedPath}"
                gate?.await()
                when {
                    meStatus != HttpStatusCode.OK -> respondJson(ERROR_UNAVAILABLE, meStatus)
                    request.url.encodedPath == "/v1/me" -> respondJson(me)
                    devicesFail && request.url.encodedPath == "/v1/me/sessions" ->
                        respondJson(ERROR_UNAVAILABLE, HttpStatusCode.ServiceUnavailable)
                    else -> respondJson("[]")
                }
            }
        store.session = stored
        session =
            SessionManager(
                AuthRemote(client),
                store,
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                onEnded = cache::clear,
            )
        return AuthRepository(AuthRemote(client), session, DeviceName { null }, cache, analytics = noAnalytics)
    }

    private fun snapshotOf(
        userId: String,
        address: String,
    ) = AccountSnapshot(
        account =
            Account(
                id = userId,
                name = null,
                identities = listOf(LinkedIdentity("i", IdentityProvider.Email, address, privateEmail = false)),
                authenticatorApp = false,
                recoveryCodesLeft = 0,
                passkeys = 0,
                hasPassword = true,
            ),
        sessions = emptyList(),
        passkeys = emptyList(),
        fetchedAt = Instant.fromEpochSeconds(NOW),
    )

    private companion object {
        const val NOW = 1_800_000_000L
        const val ADDRESS = "ann@example.com"
        val ME_WITH_ADDRESS = meResponse(profileName = "Ann2", address = ADDRESS)
        const val ME =
            """{"id":"u","display_name":"Signup Name","profile_name":"Ann2","created_at":"2026-12-01T00:00:00Z",""" +
                """"identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""
        const val ERROR_UNAVAILABLE = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""

        /** An account whose sign-up name is "Signup Name", which nothing may show. */
        private fun meResponse(
            profileName: String?,
            address: String?,
            handle: String? = null,
            profileFields: Boolean = true,
        ): String {
            fun quoted(text: String?) = text?.let { "\"$it\"" } ?: "null"
            val profile =
                if (profileFields) {
                    """"profile_name":${quoted(
                        profileName,
                    )},"handle":${quoted(handle)},"""
                } else {
                    ""
                }
            val identities =
                address?.let { """[{"id":"i","provider":"email","email":"$it","linked_at":"2026-12-01T00:00:00Z"}]""" }
                    ?: "[]"
            return """{"id":"u","display_name":"Signup Name",$profile"created_at":"2026-12-01T00:00:00Z",""" +
                """"identities":$identities,""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""
        }
    }
}
