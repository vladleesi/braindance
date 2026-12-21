// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import Check
import Heart
import androidx.compose.ui.graphics.vector.ImageVector
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.style.icons.Clock
import dev.vladleesi.braindanceapp.ui.style.icons.Dropped
import dev.vladleesi.braindanceapp.ui.style.icons.Pause
import dev.vladleesi.braindanceapp.ui.style.icons.Play

/** The icon of each status, the same wherever a status shows: a row's line, the picker's marks. */
internal fun LibraryStatus.icon(): ImageVector =
    when (this) {
        LibraryStatus.Playing -> Play
        LibraryStatus.Completed -> Check
        LibraryStatus.Backlog -> Clock
        LibraryStatus.Paused -> Pause
        LibraryStatus.Dropped -> Dropped
        LibraryStatus.Wishlist -> Heart
    }
