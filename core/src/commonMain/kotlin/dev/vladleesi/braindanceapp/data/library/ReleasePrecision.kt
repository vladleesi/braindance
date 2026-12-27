// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** How exactly a release date is known. A date is the start of its period. */
enum class ReleasePrecision {
    Day,
    Month,
    Quarter,
    Year,
}
