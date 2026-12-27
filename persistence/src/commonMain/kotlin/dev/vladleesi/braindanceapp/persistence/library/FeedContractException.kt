// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** The feed answered with something its contract does not allow, such as a live list without a name. */
internal class FeedContractException(
    message: String,
) : Exception(message)
