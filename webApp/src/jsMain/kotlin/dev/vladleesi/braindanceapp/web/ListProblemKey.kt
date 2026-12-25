// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** What is wrong with a list's name or description, or why it cannot be saved. */
@JsExport
enum class ListProblemKey {
    Name,
    Description,
    AtLimit,
    NotAvailable,
}
