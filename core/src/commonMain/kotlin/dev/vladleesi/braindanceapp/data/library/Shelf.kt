// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** Which of the two shelves a page shows. */
enum class Shelf(
    val apiName: String,
) {
    Collection("collection"),
    Wishlist("wishlist"),
}
