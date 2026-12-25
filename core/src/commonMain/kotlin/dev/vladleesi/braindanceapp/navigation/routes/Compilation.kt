// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import kotlinx.serialization.Serializable

/** A Home section that has a full list behind its See All action. */
@Serializable
enum class Compilation {
    /** Popular Right Now. */
    Popular,

    /** Most Anticipated. */
    Anticipated,

    /** Latest giveaways. */
    Giveaways,

    /** Popular of all time. */
    AllTime,
}
