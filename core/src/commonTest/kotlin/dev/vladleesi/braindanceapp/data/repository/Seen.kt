// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import kotlinx.serialization.json.JsonObject

/** One request the fake backend received: `PATCH v1/me/library/7`, its query, and its JSON body. */
data class Seen(
    val method: String,
    val path: String,
    val query: String,
    val body: JsonObject?,
) {
    override fun toString() = "$method $path"
}
