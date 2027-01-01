// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

/** One result for each row of the request, in its order. */
@Serializable
class ImportMatchAnswer(
    val results: List<ImportMatch>,
)
