// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryLimits

@Suppress("LongParameterList")
internal class RecordedScenario(
    val id: String,
    val title: String,
    val cells: List<String>,
    val limits: LibraryLimits,
    val tombstones: Int,
    val unknownGames: Set<Long>,
    val steps: List<RecordedStep>,
)
