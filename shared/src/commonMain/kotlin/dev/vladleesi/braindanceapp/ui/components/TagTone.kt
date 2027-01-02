// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

/** What a [Tag] means, which decides its fill. */
internal enum class TagTone {
    /** A ring in the tag's color: a quiet state on a surface, such as "Coming soon" or "Ended". */
    Outline,

    /** Ink words on yellow, for what should stand out: a rank, "Ends tomorrow", "Live now", "Out today", "New". */
    Yellow,

    /** Ink with a faint light edge: a quiet label on a picture, such as a giveaway's kind. */
    Ink,
}
