// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.videos

import dev.vladleesi.braindanceapp.data.Outcome
import dev.vladleesi.braindanceapp.data.safeCall
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.ui.game.toYouTubeIdOrNull

class ChannelVideoRepo(
    private val channelVideoRemote: ChannelVideoRemote,
) {
    /**
     * The channel's newest video with its ID checked again, so no address is built from an unchecked value. Null when
     * the channel has no video, the API has no route for it yet, the answer is unusable, or the request fails: the
     * video is an extra, and nothing on the page depends on it.
     */
    suspend fun latestVideo(): ChannelVideo? =
        when (val outcome = safeCall { channelVideoRemote.latestVideos() }) {
            is Outcome.Success ->
                outcome.value.firstNotNullOfOrNull { video ->
                    val id = video.id.toYouTubeIdOrNull()
                    if (id != null && video.title.isNotBlank()) video.copy(id = id) else null
                }
            is Outcome.Failure -> {
                BLogger.warning(throwable = outcome.cause, message = "Latest video unavailable")
                null
            }
        }
}
