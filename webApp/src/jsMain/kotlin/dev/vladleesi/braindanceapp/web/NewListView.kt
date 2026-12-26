// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** The result of making a list: its [id] when it is on its way, otherwise what is [problem]. */
@JsExport
class NewListView internal constructor(
    val id: String?,
    val problem: ListProblemKey?,
    /** The list's address, when it is on its way. */
    val path: String?,
)
