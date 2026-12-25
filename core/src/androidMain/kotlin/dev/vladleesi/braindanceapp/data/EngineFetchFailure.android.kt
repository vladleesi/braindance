// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data

// OkHttp reports every transport failure as an Exception.
actual fun Throwable.isEngineFetchFailure(): Boolean = false
