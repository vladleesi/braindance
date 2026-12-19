// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** A status a game can have in the library, in the order the picker lists them. */
@JsExport
enum class LibraryStatusKey {
    Playing,
    Completed,
    Backlog,
    Paused,
    Dropped,
    Wishlist,
}
