// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.common

/** How long a toast stays on Android, iOS, and the web. The apps give longer when the system asks for more time. */
object ToastTimes {
    const val PLAIN_MILLIS = 4_000

    /** With an action or a link, such as Undo or View list, so there is time to reach it. */
    const val WITH_ACTION_MILLIS = 6_000
}
