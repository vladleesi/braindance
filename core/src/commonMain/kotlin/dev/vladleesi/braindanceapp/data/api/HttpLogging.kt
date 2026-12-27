// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import io.ktor.client.HttpClientConfig

/** Logs each request and its answer in debug builds, where the platform does not already show them. */
internal expect fun HttpClientConfig<*>.installHttpLogging()
