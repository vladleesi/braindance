// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** How a shelf or list is ordered. On a list, [Added] is the order games were put on it. */
@JsExport
enum class LibrarySortKey {
    Added,
    Name,
    Release,
}
