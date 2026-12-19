// SPDX-License-Identifier: MPL-2.0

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
