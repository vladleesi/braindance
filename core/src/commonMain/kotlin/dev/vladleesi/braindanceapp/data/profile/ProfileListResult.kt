// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.library.LibraryPage

/** A page of a public list's games, and the list itself on the first page. */
data class ProfileListResult(
    val list: ProfileList?,
    val page: LibraryPage<ProfileGame>,
)
