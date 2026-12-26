// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import io.ktor.client.engine.HttpClientEngine

/** Null: this build talks to the configured API. Builds with API_FIXTURES=true compile the fixture variant instead. */
fun apiFixtureEngine(): HttpClientEngine? = null
