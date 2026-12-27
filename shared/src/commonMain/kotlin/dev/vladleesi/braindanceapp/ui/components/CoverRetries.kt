// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import coil3.Extras
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How long a cover waits after each failed load before it asks again. Two waits mean at most two more attempts. */
internal val CoverRetryDelays = listOf(1.seconds, 3.seconds)

/**
 * A cover that fails to load is asked for again a few times before the card gives up, so a request that only failed
 * because the connection had gone quiet, such as after the app was in the background, does not leave the card without
 * its image until it scrolls away. Each load is Coil's own request, with its own timeout and attempts.
 *
 * The card reports every failure with [onError] and shows its placeholder until [failed]. [attempt] changes before
 * each new try, so the request differs from the failed one and Coil runs it again.
 */
internal class CoverRetries(
    private val delays: List<Duration> = CoverRetryDelays,
) {
    /** How many loads have failed so far. */
    var failures by mutableIntStateOf(0)
        private set

    var attempt by mutableIntStateOf(0)
        private set

    /** True once the last attempt has failed: only then does the card give up and show the title. */
    val failed: Boolean get() = failures > delays.size

    fun onError() {
        failures++
    }

    /** Waits for the delay after the latest failure, then starts the next attempt. Returns at once after the last. */
    suspend fun waitAndRetry() {
        val wait = delays.getOrNull(failures - 1) ?: return
        delay(wait)
        attempt = failures
    }
}

/** Remembers the retries for [key] (the cover's URL) and runs them while the card is on screen. */
@Composable
internal fun rememberCoverRetries(key: Any?): CoverRetries {
    val retries = remember(key) { CoverRetries() }
    // Leaving composition, or a new URL, cancels the wait.
    LaunchedEffect(retries, retries.failures) { retries.waitAndRetry() }
    return retries
}

/** The same request for another attempt. The attempt number is not part of any cache key, only of the request. */
internal fun ImageRequest.forAttempt(attempt: Int): ImageRequest =
    if (attempt == 0) this else newBuilder().apply { extras[RetryAttemptKey] = attempt }.build()

private val RetryAttemptKey = Extras.Key(default = 0)
