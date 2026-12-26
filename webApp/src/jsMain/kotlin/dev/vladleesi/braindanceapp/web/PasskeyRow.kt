// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.account.AccountPasskeyRow
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlin.js.JsExport

/**
 * A passkey, newest first. Dates are written as "Dec 31, 2026"; [lastUsedOn] is null when it was never used.
 * [marksThisDevice] says a synced passkey or a security key is the one this device holds.
 */
@JsExport
class PasskeyRow internal constructor(
    row: AccountPasskeyRow,
    val kind: PasskeyKindKey,
) {
    val id: String = row.id
    val name: String = row.name
    val marksThisDevice: Boolean = row.marksThisDevice
    val addedOn: String? = row.addedOn?.formatShortDate()
    val lastUsedOn: String? = row.lastUsedOn?.formatShortDate()
}
