// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.ListHeader
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** What a list's header shows. [isPublic] is whether the list shows on the player's public profile. */
@JsExport
class ListHeaderView internal constructor(
    internal val header: ListHeader,
) {
    val id: String = header.id
    val name: String = header.name
    val description: String? = header.description
    val count: Int = header.gameCount
    val countText: String = header.gameCount.withThousandsSeparators()
    val isPublic: Boolean = header.isPublic
}
