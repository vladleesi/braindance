// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogVerdict

/** What the editor asks of its view model. */
internal data class GameLogActions(
    val onVerdict: (LogVerdict) -> Unit = {},
    val onStatus: (LibraryStatus) -> Unit = {},
    val onEdition: (Long?) -> Unit = {},
    val onCopyKind: (CopyKind) -> Unit = {},
    val onPlace: (CopyPlace) -> Unit = {},
    val onPlatform: (Int) -> Unit = {},
    val onHours: (String) -> Unit = {},
    val onStartedOn: (String?) -> Unit = {},
    val onFinishedOn: (String?) -> Unit = {},
    val onAllAchievements: (Boolean) -> Unit = {},
    val onNotes: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onKeepEditing: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

internal fun GameLogViewModel.actions(): GameLogActions =
    GameLogActions(
        onVerdict = ::setVerdict,
        onStatus = ::setStatus,
        onEdition = ::setEdition,
        onCopyKind = ::chooseCopyKind,
        onPlace = ::togglePlace,
        onPlatform = ::setPlatform,
        onHours = ::setHours,
        onStartedOn = ::setStartedOn,
        onFinishedOn = ::setFinishedOn,
        onAllAchievements = ::setAllAchievements,
        onNotes = ::setNotes,
        onSave = ::save,
        onClose = { close() },
        onKeepEditing = ::keepEditing,
        onDiscard = ::discard,
        onRemove = { remove() },
        onRetry = ::retry,
    )
