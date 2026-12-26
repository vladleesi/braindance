// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.json.JsonObject

/** One request the fake backend received: `PATCH v1/me/library/7`, its query, its JSON body, and its preconditions. */
data class Seen(
    val method: String,
    val path: String,
    val query: String,
    val body: JsonObject?,
    val ifMatch: String? = null,
    val ifNoneMatch: String? = null,
) {
    override fun toString() = "$method $path"
}
