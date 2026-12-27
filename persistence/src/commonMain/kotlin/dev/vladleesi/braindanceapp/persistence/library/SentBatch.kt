// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/**
 * The changes one request carries. It reads as the list of [PendingRow]s, and [known] names those whose key the server
 * has delivered or answered with before, by kind and entity key.
 */
internal class SentBatch(
    private val rows: List<PendingRow>,
    private val known: Set<Pair<String, String>>,
) : List<PendingRow> by rows {
    fun isKnown(row: PendingRow): Boolean = (row.kind to row.entityKey) in known

    // A list equals any list with the same rows, and the delegation does not carry that over.
    override fun equals(other: Any?): Boolean = rows == other

    override fun hashCode(): Int = rows.hashCode()

    override fun toString(): String = rows.toString()
}
