// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Android's engine against a server on this computer that answers game reads and never answers a refresh, as an API
 * whose origin hangs. OkHttp's own read timeout ends each attempt before Ktor's request timeout, as it often does
 * in the app, where both are 10 s. Here OkHttp's is 200 ms and the refresh's 2 s, so it always wins and the test takes
 * about a second.
 */
class OkHttpRefreshTimeoutTest {
    private val connections = AtomicInteger()
    private val refreshConnections = Collections.synchronizedList(mutableListOf<Int>())
    private val gameConnections = Collections.synchronizedList(mutableListOf<Int>())
    private val server = ServerSocket(0, BACKLOG, InetAddress.getLoopbackAddress())

    init {
        thread(isDaemon = true) {
            while (true) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                val id = connections.incrementAndGet()
                thread(isDaemon = true) { runCatching { serve(socket, id) } }
            }
        }
    }

    @AfterTest
    fun stopServer() {
        server.close()
    }

    @Test
    fun aRefreshOnAHangingConnectionGetsItsThirdAttempt() {
        val engine =
            OkHttp.create {
                preconfigured =
                    OkHttpClient
                        .Builder()
                        .readTimeout(ENGINE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                        .connectTimeout(ENGINE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                        .build()
            }
        lateinit var manager: SessionManager
        val client =
            BackendClient.build(debugHttpLogging = false, baseUrl = "http://127.0.0.1:${server.localPort}", engine) {
                tokens = { manager }
            }
        val store =
            MemoryTokenStore().apply {
                session =
                    StoredSession(
                        "u",
                        "r1",
                        "a1",
                        accessExpiresAtEpochSeconds = 0,
                    )
            }
        manager =
            SessionManager(AuthRemote(client, refreshTimeout = 2.seconds), store, retryDelay = { 50.milliseconds })

        runBlocking(Dispatchers.IO) {
            // A game read first, as on an app start, so the refresh goes out on a connection that is already open.
            client.get("v1/giveaways")
            val failure = runCatching { manager.accessToken() }.exceptionOrNull()

            assertIs<AuthException>(failure)
            val causes = generateSequence<Throwable>(failure) { it.cause }.toList()
            assertTrue(causes.any { it is SocketTimeoutException }, "ended by OkHttp's own timer: $causes")
            assertEquals(3, refreshConnections.size, "three attempts: each timeout allows the next")
            assertEquals(gameConnections.single(), refreshConnections.first(), "the first went on the open connection")
            assertEquals("r1", store.session?.refreshToken, "the session is kept")
        }
        client.close()
    }

    private fun serve(
        socket: Socket,
        connection: Int,
    ) {
        val input = socket.getInputStream().buffered()
        val output = socket.getOutputStream()
        while (true) {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val byte = input.read()
                if (byte < 0) return
                head.append(byte.toChar())
            }
            val length =
                Regex("(?i)content-length: (\\d+)")
                    .find(head)
                    ?.groupValues
                    ?.get(1)
                    ?.toInt() ?: 0
            repeat(length) { if (input.read() < 0) return }
            if (head.startsWith("POST /v1/auth/refresh")) {
                // Never answered: the connection stays open until the client gives up.
                refreshConnections += connection
            } else {
                gameConnections += connection
                output.write(
                    "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n[]".toByteArray(),
                )
                output.flush()
            }
        }
    }

    private companion object {
        const val BACKLOG = 50
        const val ENGINE_TIMEOUT_MILLIS = 200L
    }
}
