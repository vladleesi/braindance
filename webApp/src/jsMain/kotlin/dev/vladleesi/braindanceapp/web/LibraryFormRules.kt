// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import kotlin.js.JsExport

/** The limits the library's text fields keep. Kotlin cleans every value again before it is sent. */
@JsExport
class LibraryFormRules internal constructor() {
    val maxName: Int = LibraryRules.MAX_NAME_LENGTH
    val maxDescription: Int = LibraryRules.MAX_DESCRIPTION_LENGTH
    val maxSearch: Int = LibraryRules.MAX_SEARCH_LENGTH
}
