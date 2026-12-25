// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.giveaways

import dev.vladleesi.braindanceapp.data.config.ApiConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get

class GamerPowerRemote(
    private val backendHttpClient: HttpClient,
) {
    suspend fun giveaways(): List<GiveawayResponse> = backendHttpClient.get(ApiConfig.Endpoints.GIVEAWAYS).body()

    /** Null when the backend answers with an empty body for this ID. */
    suspend fun giveaway(id: Int): GiveawayResponse? =
        backendHttpClient.get("${ApiConfig.Endpoints.GIVEAWAYS}/$id").body()
}
