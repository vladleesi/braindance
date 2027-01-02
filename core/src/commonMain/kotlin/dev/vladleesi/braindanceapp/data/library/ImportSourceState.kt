// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

@Serializable
class ImportSourceState(
    val available: Boolean,
    val connected: Boolean,
)
