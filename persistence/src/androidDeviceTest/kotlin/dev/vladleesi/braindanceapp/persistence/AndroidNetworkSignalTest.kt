// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vladleesi.braindanceapp.persistence.library.NetworkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

/**
 * The library's network signal on a real connectivity service (C5-29): the state arrives at once, a registration never
 * outlives its collection, the connections are dropped when the network comes back, and a signal that cannot register
 * ends quietly. The emulator's own connectivity is used, so the first test needs the emulator to have a network.
 */
@RunWith(AndroidJUnit4::class)
class AndroidNetworkSignalTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private fun shell(command: String) {
        ParcelFileDescriptor
            .AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    // `cmd connectivity airplane-mode` and adoptShellPermissionIdentity came with Android 10. Before it, the shell user
    // switches mobile data with svc, and the test switches Wi-Fi itself, because on some emulator images the shell
    // user may not (its svc fails with a SecurityException that the shell does not report).
    private val hasAirplaneModeCommand = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    private fun cutNetwork() {
        if (hasAirplaneModeCommand) {
            shell("cmd connectivity airplane-mode enable")
        } else {
            shell("svc data disable")
            switchWifi(on = false)
        }
    }

    private fun restoreNetwork() {
        if (hasAirplaneModeCommand) {
            shell("cmd connectivity airplane-mode disable")
        } else {
            shell("svc data enable")
            switchWifi(on = true)
        }
    }

    // Apps may switch Wi-Fi only before Android 10, which is the only place this runs.
    @Suppress("DEPRECATION")
    private fun switchWifi(on: Boolean) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        assertTrue("Wi-Fi did not switch ${if (on) "on" else "off"}", wifi.setWifiEnabled(on))
    }

    @Test
    fun theLibraryDeclaresTheNetworkStatePermissionItself() {
        assertEquals(
            PackageManager.PERMISSION_GRANTED,
            context.checkSelfPermission(Manifest.permission.ACCESS_NETWORK_STATE),
        )
    }

    @Test
    fun theFirstStateArrivesWithinFiveSecondsAndTheNetworkIsUsable() =
        runBlocking {
            val state = withTimeout(5.seconds) { AndroidNetworkSignal(context, evictIdle = {}).states().first() }

            assertTrue("$state", state.usable)
        }

    @Test
    fun aHundredAndFiftyCollectionsInARowThrowNothingAndEachDeliversAState() =
        runBlocking {
            val signal = AndroidNetworkSignal(context, evictIdle = {})

            repeat(150) { withTimeout(5.seconds) { signal.states().first() } }
        }

    @Test
    fun theIdleConnectionsAreDroppedOnceWhenTheNetworkComesBack() {
        val evictions = AtomicInteger()
        val states = Collections.synchronizedList(mutableListOf<NetworkState>())
        val scope = CoroutineScope(Dispatchers.Default)
        val collecting: Job =
            scope.launch {
                AndroidNetworkSignal(context) { evictions.incrementAndGet() }.states().collect {
                    states +=
                        it
                }
            }
        if (hasAirplaneModeCommand) instrumentation.uiAutomation.adoptShellPermissionIdentity()
        try {
            val seen = { "states $states, default network ${defaultNetwork()}" }
            waitUntil(10_000, seen) { states.any { it.usable } }
            cutNetwork()
            waitUntil(20_000, seen) { states.any { !it.usable } }
            val lostAt = states.indexOfLast { !it.usable }
            restoreNetwork()
            waitUntil(60_000, seen) { states.drop(lostAt + 1).any { it.usable } }
            // The emulator may switch its default network once more as the radios come back.
            Thread.sleep(3_000)

            val delivered = states.toList()
            val arrivals =
                delivered.indices.count { index ->
                    val state = delivered[index]
                    val before = delivered.getOrNull(index - 1)
                    state.usable && (before?.usable != true || before.identity != state.identity)
                }
            assertTrue("the network was lost and came back: $delivered", arrivals >= 2)
            assertEquals(
                "the idle connections go when a usable network arrives or changes, not for each callback: $delivered",
                arrivals,
                evictions.get(),
            )
        } finally {
            restoreNetwork()
            if (hasAirplaneModeCommand) instrumentation.uiAutomation.dropShellPermissionIdentity()
            collecting.cancel()
        }
    }

    @Test
    fun aSignalThatCannotRegisterEndsWithoutAnError() =
        runBlocking {
            val noService =
                object : ContextWrapper(context) {
                    override fun getSystemService(name: String): Any? = null
                }

            assertEquals(emptyList<NetworkState>(), AndroidNetworkSignal(noService, evictIdle = {}).states().toList())
        }

    // What the device itself takes as its network, to tell a cut the emulator ignored from a loss the signal missed.
    private fun defaultNetwork(): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork ?: return "none"
        return "$network ${manager.getNetworkCapabilities(network)}"
    }

    private fun waitUntil(
        millis: Long,
        seen: () -> String,
        condition: () -> Boolean,
    ) {
        val end = SystemClock.elapsedRealtime() + millis
        while (SystemClock.elapsedRealtime() < end && !condition()) Thread.sleep(100)
        assertTrue("timed out after $millis ms: ${seen()}", condition())
    }
}
