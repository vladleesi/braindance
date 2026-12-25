// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** What a notice says, as a closed set. Each kind's words, with the values that fill them, are the web app's. */
@JsExport
enum class NoticeKind {
    AddedToStatus,
    MovedToStatus,
    MovedFromWishlist,
    AddedToWishlist,
    RemovedFromWishlist,
    RemovedFromCollection,
    AddedToList,
    RemovedFromList,
    ListDeleted,
    FailedNetwork,
    FailedTooManyRequests,
    FailedUnavailable,
    FailedGameNotAddable,
    FailedListGone,
    FailedLibraryFull,
    FailedListFull,
    FailedListItemsFull,
    FailedListLimit,
    FailedOther,
}
