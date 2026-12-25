// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlinx.coroutines.CoroutineScope

/** The coroutine scope the library's writes run in. It outlives every screen and ends with the page. */
internal class LibraryScope(
    val scope: CoroutineScope,
)
