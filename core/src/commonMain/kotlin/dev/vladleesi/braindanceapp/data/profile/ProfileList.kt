// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.datetime.LocalDate

/**
 * A public list. [coverUrls] holds up to four covers on a list card and none on a list's own page. [shortId] is on a
 * list's own page only, and only when the API said no other public list starts like [id] and the text is that start.
 */
data class ProfileList(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
    val updatedOn: LocalDate,
    val coverUrls: List<String>,
    val shortId: String? = null,
) {
    /** What a link to this list holds: [shortId] when there is one, else the whole [id], both as the API gave them. */
    val linkId: String get() = shortId ?: id
}
