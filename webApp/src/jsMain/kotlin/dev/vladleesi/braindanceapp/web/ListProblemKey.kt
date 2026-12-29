// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/**
 * What is wrong with a list's name or description, or why it cannot be saved. The last four are how a save of a list
 * ended when it did not save ([ListSaveView]): the list [Changed] since the form showed it, the answer was lost
 * ([Unknown]), the server asks to wait ([TooManyRequests]), or it would not take it ([Refused]). [NotAvailable] is
 * a list that is not there any more.
 */
@JsExport
enum class ListProblemKey {
    Name,
    Description,
    AtLimit,
    NotAvailable,
    Changed,
    Unknown,
    TooManyRequests,
    Refused,
}
