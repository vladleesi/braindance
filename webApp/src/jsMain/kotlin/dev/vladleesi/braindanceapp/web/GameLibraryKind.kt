// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** One game's library buttons. */
@JsExport
enum class GameLibraryKind {
    Unknown,
    SignedOut,
    Failed,
    NotInLibrary,
    OnWishlist,
    InCollection,
}
