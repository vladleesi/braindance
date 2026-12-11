// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation.routes

import kotlinx.serialization.Serializable

/** A Home section that has a full list behind its See All action. */
@Serializable
enum class Compilation {
    /** Popular Right Now. */
    Popular,

    /** Most Anticipated. */
    Anticipated,

    /** Latest Giveaways. */
    Giveaways,

    /** Popular of all time. */
    AllTime,
}
