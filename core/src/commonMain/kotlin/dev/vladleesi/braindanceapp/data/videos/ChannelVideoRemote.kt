// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.videos

import dev.vladleesi.braindanceapp.data.config.ApiConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get

class ChannelVideoRemote(
    private val backendHttpClient: HttpClient,
) {
    /** At most one video. The list is empty while the channel has none. */
    suspend fun latestVideos(): List<ChannelVideo> = backendHttpClient.get(ApiConfig.Endpoints.LATEST_VIDEO).body()
}
