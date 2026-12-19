// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

@Serializable
data class LibraryOverview(
    val collection: StatusCounts,
    val wishlist: Int,
    val lists: List<OverviewList>,
    val limits: LibraryLimits,
)
