// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

/**
 * The passkeys part of Account: the listed [rows], newest first, whether adding one is offered ([add]), and the hint
 * under Add ([note]). When the list could not be read, [add] is [Add.Unread], there are no rows and no note, because
 * "none yet" and Add would both be guesses.
 */
data class AccountPasskeys(
    val rows: List<AccountPasskeyRow>,
    val add: Add,
    val note: Note?,
) {
    enum class Add {
        /** The list could not be read: offer Try again, never Add. */
        Unread,

        /** This device can make one and does not hold one of the account's already. */
        Offered,

        /** There are none and this device cannot add one. */
        Unsupported,

        /** Nothing to offer, because there are some already. */
        Hidden,
    }

    enum class Note {
        /** The options are on their way and the device's sheet is open. */
        Opening,

        /** The backend is checking the new passkey. */
        Saving,

        /** There are none yet. */
        NoneYet,
    }
}
