// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ReleaseDate

/** A game on someone's public profile. [status] is set on the Games tab only. */
data class ProfileGame(
    val gameId: Long,
    val name: String,
    val coverUrl: String?,
    val release: ReleaseDate?,
    val status: LibraryStatus?,
)
