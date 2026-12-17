// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.request.get

/** Which of the two shelves a page shows. */
enum class Shelf(
    val apiName: String,
) {
    Collection("collection"),
    Wishlist("wishlist"),
}
