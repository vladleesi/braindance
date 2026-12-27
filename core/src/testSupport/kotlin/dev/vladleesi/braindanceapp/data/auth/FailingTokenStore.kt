// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/** A token store that fails with [failure] until a test clears it, as a Keychain does that is locked. */
class FailingTokenStore(
    var failure: Exception? = IllegalStateException("Keychain read failed: -34018"),
) : MemoryTokenStore() {
    var reads = 0
        private set

    override suspend fun read(): StoredSession? {
        reads += 1
        failure?.let { throw it }
        return super.read()
    }

    override suspend fun write(session: StoredSession) {
        failure?.let { throw it }
        super.write(session)
    }

    override suspend fun clear() {
        failure?.let { throw it }
        super.clear()
    }
}
