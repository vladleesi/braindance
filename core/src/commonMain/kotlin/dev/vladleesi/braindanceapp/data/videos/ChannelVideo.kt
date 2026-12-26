// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.videos

import kotlinx.serialization.Serializable

/** A video of the Braindance YouTube channel, as the API names it: its [id] and its [title] in plain text. */
@Serializable
data class ChannelVideo(
    val id: String,
    val title: String,
)
