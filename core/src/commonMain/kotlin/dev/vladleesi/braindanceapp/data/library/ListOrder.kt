// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** How a list's games are ordered. */
enum class ListOrder(
    val apiName: String,
) {
    /** In the order they were added. */
    Added("list"),
    Name("name"),
    Release("release"),
}
