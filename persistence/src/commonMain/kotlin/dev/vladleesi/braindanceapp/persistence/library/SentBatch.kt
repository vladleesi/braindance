// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/**
 * The changes one request carries. It reads as the list of [PendingRow]s, and [known] names those whose key the server
 * has delivered or answered with before, by kind and entity key. [counting] is what the device knew of each entry and
 * list when the batch was read, which is all its answer may count: a press made while the request is on its way
 * changes nothing about this batch.
 */
internal class SentBatch(
    private val rows: List<PendingRow>,
    private val known: Set<Pair<String, String>>,
    private val counting: Map<Pair<String, String>, CountingRead> = emptyMap(),
) : List<PendingRow> by rows {
    fun isKnown(row: PendingRow): Boolean = (row.kind to row.entityKey) in known

    fun readOf(row: PendingRow): CountingRead? = counting[row.kind to row.entityKey]

    // A list equals any list with the same rows, and the delegation does not carry that over.
    override fun equals(other: Any?): Boolean = rows == other

    override fun hashCode(): Int = rows.hashCode()

    override fun toString(): String = rows.toString()
}

/** What the device knew of the server's copy of a change when its batch was read: held, and shown publicly. */
internal class CountingRead(
    val onServer: Boolean,
    val isPublic: Boolean,
)
