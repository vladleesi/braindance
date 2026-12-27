// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

@Suppress("LongParameterList")
internal class RecordedStep(
    val atMillis: Long,
    val igdbUp: Boolean,
    val scripted: Boolean,
    val anonymous: Boolean,
    val request: RecordedRequest,
    val answer: RecordedAnswer,
)
