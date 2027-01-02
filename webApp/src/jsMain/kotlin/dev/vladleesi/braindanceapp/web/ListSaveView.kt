// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.ListSave
import kotlin.js.JsExport

/**
 * How saving a list ended. [problem] is null when the server holds what was typed, and otherwise says what happened
 * and, for a field the library refuses, which. After a [ListProblemKey.Changed] save, [now] is what the server holds.
 */
@JsExport
class ListSaveView internal constructor(
    save: ListSave,
) {
    val problem: ListProblemKey? =
        when (save) {
            ListSave.Saved -> null
            is ListSave.Changed -> ListProblemKey.Changed
            is ListSave.Rejected -> if (save.inName) ListProblemKey.Name else ListProblemKey.Description
            ListSave.Unknown -> ListProblemKey.Unknown
            is ListSave.Refused -> if (save.tooManyRequests) ListProblemKey.TooManyRequests else ListProblemKey.Refused
            ListSave.Gone -> ListProblemKey.NotAvailable
        }
    val now: ListHeaderView? = (save as? ListSave.Changed)?.let { ListHeaderView(it.now) }
}
