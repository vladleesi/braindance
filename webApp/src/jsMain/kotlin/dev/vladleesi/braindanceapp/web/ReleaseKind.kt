// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** How a release date reads on a card. */
@JsExport
enum class ReleaseKind {
    Day,
    Month,
    Quarter,
    Year,

    /** No date is known. The web app writes "To be announced". */
    ToBeAnnounced,
}
