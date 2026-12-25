// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.datetime.LocalDate

/** A public list. [coverUrls] holds up to four covers on a list card and none on a list's own page. */
data class ProfileList(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
    val updatedOn: LocalDate,
    val coverUrls: List<String>,
)
