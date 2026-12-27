// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** How a shelf or a list is ordered. A list's own order is [ListOrder]. */
enum class ShelfOrder(
    val apiName: String,
) {
    /** Newest first. */
    Added("added"),

    /** A to Z, ignoring case. */
    Name("name"),

    /** By the end of the release period, soonest first, to be announced last. */
    Release("release"),
}
