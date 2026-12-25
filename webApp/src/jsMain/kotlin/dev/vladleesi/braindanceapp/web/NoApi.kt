// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.io.IOException
import org.koin.dsl.module

/**
 * The HTTP client of a build without an API, such as a pull request's or a contributor's without `local.properties`.
 * Every request fails as a lost connection before anything is sent, so the app starts, asks nothing of any server, and
 * every screen shows its ordinary failure state. Production deployments cannot be built this way: their workflows
 * require the API's address.
 */
internal val noApiModule =
    module {
        single<HttpClient> { HttpClient { install(RefuseEveryRequest) } }
    }

private val RefuseEveryRequest =
    createClientPlugin("BraindanceNoApi") {
        onRequest { _, _ -> throw IOException("This build has no API") }
    }
