// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/**
 * The latest library notice. [status] names the status of the status kinds, [name] the list of the list kinds,
 * [listPath] the list that "View list" opens, and [count] with [countText] the limit a cap notice names, when known.
 */
@JsExport
@Suppress("LongParameterList")
class LibraryNoticeView internal constructor(
    val id: Int,
    val kind: NoticeKind,
    val status: LibraryStatusKey?,
    val name: String?,
    val listPath: String?,
    val count: Int?,
    val countText: String?,
    val canUndo: Boolean,
)
