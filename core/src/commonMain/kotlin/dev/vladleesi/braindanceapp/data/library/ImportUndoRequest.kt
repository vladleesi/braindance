// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The import to take back. The same request is sent until [ImportUndo.done]. */
@Serializable
class ImportUndoRequest(
    @SerialName("import_id") val importId: String,
)
