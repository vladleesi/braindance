// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data

// Ktor's fetch engine rejects with `Error("Fail to fetch", reason)` (Ktor 3.6.2, compatibility/Utils.kt). Kotlin/JS
// passes the browser's own reason through as it is, a JavaScript TypeError rather than a Kotlin exception. A Kotlin
// exception as the cause means the failure came from Kotlin code.
private const val FETCH_FAILURE = "Fail to fetch"

actual fun Throwable.isEngineFetchFailure(): Boolean =
    this is Error && message == FETCH_FAILURE && cause.let { it != null && it !is Exception && it !is Error }
