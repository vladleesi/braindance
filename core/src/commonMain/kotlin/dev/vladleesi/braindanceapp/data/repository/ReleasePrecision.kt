// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** How exactly a release date is known. A date is the start of its period. */
enum class ReleasePrecision {
    Day,
    Month,
    Quarter,
    Year,
}
