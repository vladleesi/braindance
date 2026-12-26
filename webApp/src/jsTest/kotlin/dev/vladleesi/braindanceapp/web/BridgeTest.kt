// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The contract React's `useSyncExternalStore` relies on, and what a holder's `dispose()` promises. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class BridgeTest : FacadeTest() {
    @Test
    fun getReturnsTheSameInstanceUntilTheValueChanges() {
        val observable = Observable("a")
        val first = observable.get()

        observable.set("a".substring(0))

        assertSame(first, observable.get())
        observable.set("b")
        assertEquals("b", observable.get())
    }

    @Test
    fun aListenerIsNotCalledWhileSubscribingAndOncePerChange() {
        val observable = Observable(listOf(1))
        var calls = 0

        observable.subscribe { calls++ }
        assertEquals(0, calls, "subscribing calls nothing")

        observable.set(listOf(2))
        assertEquals(1, calls)
        val same = observable.get()
        observable.set(same)
        assertEquals(1, calls, "the same instance again is no change")
        observable.set(listOf(3))
        assertEquals(2, calls)
    }

    @Test
    fun unsubscribingStopsCallsAndIsIdempotent() {
        val observable = Observable(0)
        var calls = 0
        var otherCalls = 0
        val unsubscribe = observable.subscribe { calls++ }
        observable.subscribe { otherCalls++ }

        unsubscribe()
        unsubscribe()
        observable.set(1)

        assertEquals(0, calls)
        assertEquals(1, otherCalls, "the other listener is still there")
    }

    @Test
    fun aListenerThatUnsubscribesAnotherDuringANotificationStopsIt() {
        val observable = Observable(0)
        var secondCalls = 0
        lateinit var unsubscribeSecond: () -> Unit
        observable.subscribe { unsubscribeSecond() }
        unsubscribeSecond = observable.subscribe { secondCalls++ }

        observable.set(1)

        assertEquals(0, secondCalls)
    }

    @Test
    fun aListenerSubscribedDuringANotificationWaitsForTheNextChange() {
        val observable = Observable(0)
        var lateCalls = 0
        var subscribed = false
        observable.subscribe {
            if (!subscribed) {
                subscribed = true
                observable.subscribe { lateCalls++ }
            }
        }

        observable.set(1)
        assertEquals(0, lateCalls, "not told about the change it was subscribed during")
        observable.set(2)
        assertEquals(1, lateCalls)
    }

    @Test
    fun aListenerThatUnsubscribesItselfDoesNotStopTheOthers() {
        val observable = Observable(0)
        var selfCalls = 0
        var otherCalls = 0
        lateinit var unsubscribeSelf: () -> Unit
        unsubscribeSelf =
            observable.subscribe {
                selfCalls++
                unsubscribeSelf()
            }
        observable.subscribe { otherCalls++ }

        observable.set(1)
        observable.set(2)

        assertEquals(1, selfCalls)
        assertEquals(2, otherCalls)
    }

    @Test
    fun theSameListenerSubscribedTwiceIsTwoSubscriptions() {
        // React may subscribe again before it unsubscribes the old subscription, with the same function.
        val observable = Observable(0)
        var calls = 0
        val listener: () -> Unit = { calls++ }
        val unsubscribeFirst = observable.subscribe(listener)
        observable.subscribe(listener)

        observable.set(1)
        assertEquals(2, calls)
        unsubscribeFirst()
        observable.set(2)

        assertEquals(3, calls, "only the first subscription is gone")
    }

    @Test
    fun aChangeMadeByAListenerReachesEveryListenerAfterIt() {
        // A listener can cause a new value while it is told about one, as a React render that issues a command can.
        val observable = Observable(0)
        val seen = mutableListOf<Int>()
        observable.subscribe { if (observable.get() == 1) observable.set(2) }
        observable.subscribe { seen += observable.get() }

        observable.set(1)

        assertEquals(2, observable.get())
        assertEquals(2, seen.last(), "the last call reads the newest value")
    }

    @Test
    fun aNullableValueCanBecomeNullAndBack() {
        val observable = Observable<String?>("a")
        var calls = 0
        observable.subscribe { calls++ }

        observable.set(null)
        observable.set(null)
        assertEquals(null, observable.get())
        observable.set("b")

        assertEquals("b", observable.get())
        assertEquals(2, calls)
    }

    @Test
    fun aDerivedViewMakesAViewOnlyWhenItsInputsChange() {
        var views = 0
        val derived =
            DerivedView(listOf(1)) { inputs ->
                views++
                "view of $inputs"
            }
        var calls = 0
        derived.observable.subscribe { calls++ }
        val first = derived.value

        derived.publish(listOf(1))

        assertSame(first, derived.value, "equal inputs keep the view instance")
        assertEquals(1, views)
        assertEquals(0, calls)
        derived.publish(listOf(2))
        assertEquals("view of [2]", derived.value)
        assertEquals(2, views)
        assertEquals(1, calls)
    }

    @Test
    fun aDerivedViewFollowsItsInputsUntilItsJobIsCancelled() =
        runFacadeTest {
            val inputs = MutableStateFlow(1)
            val derived = DerivedView(inputs.value) { "view $it" }
            var calls = 0
            derived.observable.subscribe { calls++ }

            val job = derived.follow(this, inputs)
            runCurrent()
            assertEquals(0, calls, "the current inputs are already the view")
            inputs.value = 2
            runCurrent()
            assertEquals("view 2", derived.value)
            assertEquals(1, calls)

            job.cancel()
            inputs.value = 3
            runCurrent()

            assertEquals("view 2", derived.value)
            assertEquals(1, calls)
        }

    @Test
    fun aHoldersViewStaysTheSameInstanceWhenNothingChanged() =
        runFacadeTest {
            val screen =
                app { json("""[{"id":42,"name":"Game"}]""") }
                    .openGame(42)
                    .alsoDisposeLater { dispose() }
            var calls = 0
            screen.state.subscribe { calls++ }
            runCurrent()
            val loaded = screen.state.get()
            val callsAfterLoad = calls

            runCurrent()

            assertSame(loaded, screen.state.get())
            assertEquals(callsAfterLoad, calls)
            assertEquals(DetailPhase.Ready, loaded.phase)
            assertEquals("Game", loaded.game?.name)
        }

    @Test
    fun disposeCancelsARunningRequestSoItNeverChangesState() =
        runFacadeTest {
            val screen =
                app {
                    delay(SLOW_RESPONSE_MS)
                    json("""[{"id":42,"name":"Late"}]""")
                }.openGame(42)
            var calls = 0
            screen.state.subscribe { calls++ }
            runCurrent()
            assertEquals(1, requestsTo("/v1/games/details"), "the request started before dispose")
            val before = screen.state.get()
            val callsAtDispose = calls

            screen.dispose()
            advanceTimeBy(SLOW_RESPONSE_MS * 2)
            runCurrent()

            assertSame(before, screen.state.get())
            assertEquals(DetailPhase.Loading, screen.state.get().phase)
            assertEquals(callsAtDispose, calls, "no listener call after dispose")
        }

    @Test
    fun disposeIsIdempotentAndCommandsAfterItDoNothing() =
        runFacadeTest {
            val screen = app { failure() }.openHome().alsoDisposeLater { dispose() }
            runCurrent()
            assertEquals(
                LoadStatus.Failed,
                screen.state
                    .get()
                    .popular.status,
            )
            val requestsBefore = requests.size

            screen.dispose()
            screen.dispose()
            screen.retry(HomeSection.Popular)
            screen.refresh()
            screen.pageShown()
            runCurrent()

            assertEquals(requestsBefore, requests.size)
        }

    @Test
    fun aDisposedSignInScreenStopsListeningForThePageCache() =
        runFacadeTest {
            val restore = PageRestore()
            val screen = app(restored = restore) { failure() }.openSignIn(null)
            assertEquals(1, restore.listening)

            screen.dispose()
            screen.dispose()

            assertEquals(0, restore.listening)
        }

    @Test
    fun theViewModelsRunOnTheBrowsersOwnMainDispatcher() {
        // Without a test dispatcher: the view model scope must start on Kotlin/JS's main dispatcher.
        Dispatchers.resetMain()
        val app = createBraindance(testConfig(), WebServices(credentials = FakeCredentials()), null)
        val screen = app.openSignIn(null)

        assertEquals(SignInStageKind.Options, screen.state.get().stage)
        screen.dispose()
        app.close()
        assertTrue(
            screen.state
                .get()
                .providers
                .isNotEmpty(),
        )
    }

    private companion object {
        // Within the client's 5-second timeout, so the answer would arrive if nothing cancelled it.
        const val SLOW_RESPONSE_MS = 3_000L
    }
}
