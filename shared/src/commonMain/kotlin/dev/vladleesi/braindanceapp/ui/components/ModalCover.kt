// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Which modal dialogs are open, for what must hold back while one is: C3's toasts stay out from under every dialog,
 * this one's lost-changes dialog included. [AppDialog] covers for as long as it is shown. Each cover is a token that
 * only its own [uncover] can remove, so a count cannot drift: removing one twice changes nothing, and a dialog that
 * leaves can never uncover another.
 */
@Stable
internal class ModalCover {
    private val covers = mutableStateSetOf<Token>()

    /** Whether any dialog is on screen now. */
    val isCovered: Boolean get() = covers.isNotEmpty()

    /** Starts a cover. Hand the token to [uncover] when the dialog goes. */
    fun cover(): Token = Token().also { covers.add(it) }

    /** Ends the cover [token] started. A token that is already gone is ignored. */
    fun uncover(token: Token) {
        covers.remove(token)
    }

    /** One dialog's cover. Each is its own object, so two dialogs never share one. */
    class Token internal constructor()
}

/**
 * The cover of the screen's own scaffold. Null where there is none, such as in a preview, where a dialog covers
 * nothing else and no shared default can leak between screens.
 */
internal val LocalModalCover = staticCompositionLocalOf<ModalCover?> { null }

/** Covers for as long as the composition that calls it stays, so toasts hold back. Does nothing without a cover. */
@Composable
internal fun ModalCoverEffect() {
    val modalCover = LocalModalCover.current ?: return
    DisposableEffect(modalCover) {
        val token = modalCover.cover()
        onDispose { modalCover.uncover(token) }
    }
}
