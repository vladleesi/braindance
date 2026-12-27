// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/**
 * Whether the device has a network that can carry a request now, and which one. [identity] names the default network
 * (an Android network, an iOS interface type) and is null when there is none: a change from one identity to another
 * while connected is a switch, such as Wi-Fi to cellular, after which a connection that was kept open may be dead.
 */
internal data class NetworkState(
    val usable: Boolean,
    val identity: String? = null,
)
