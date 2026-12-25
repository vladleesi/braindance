// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** Where a game stands, as a card says it. */
@JsExport
enum class StandingKind {
    NotInLibrary,
    OnWishlist,

    /** In the collection. [LibraryCard.status] is the status, or null for one this app does not know. */
    InCollection,
}
