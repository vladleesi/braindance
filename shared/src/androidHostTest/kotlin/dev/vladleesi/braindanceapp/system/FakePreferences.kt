// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import android.content.SharedPreferences

/**
 * The part of `SharedPreferences` the Android actuals use, kept in memory. [getString] throws `ClassCastException`
 * for a value that is not text, as the real one does, so a test shows what a reader that calls it would do. [writes]
 * holds every text value an editor was asked to put and saved, in order. [applies] and [commits] count how it was
 * saved, because `apply` returns at once and `commit` waits for the disk.
 */
internal class FakePreferences(
    initial: Map<String, Any> = emptyMap(),
) : SharedPreferences {
    private val values = initial.toMutableMap()
    val writes = mutableListOf<Pair<String, String?>>()
    var applies = 0
        private set
    var commits = 0
        private set

    override fun getAll(): MutableMap<String, *> = values.toMutableMap()

    override fun getString(
        key: String,
        defValue: String?,
    ): String? = if (key in values) values[key] as String else defValue

    override fun getStringSet(
        key: String,
        defValues: MutableSet<String>?,
    ): MutableSet<String>? = error("not used")

    override fun getInt(
        key: String,
        defValue: Int,
    ): Int = error("not used")

    override fun getLong(
        key: String,
        defValue: Long,
    ): Long = error("not used")

    override fun getFloat(
        key: String,
        defValue: Float,
    ): Float = error("not used")

    override fun getBoolean(
        key: String,
        defValue: Boolean,
    ): Boolean = error("not used")

    override fun contains(key: String): Boolean = key in values

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val pending = mutableListOf<Pair<String, String?>>()

        override fun putString(
            key: String,
            value: String?,
        ): SharedPreferences.Editor = also { pending += key to value }

        override fun putStringSet(
            key: String,
            values: MutableSet<String>?,
        ): SharedPreferences.Editor = error("not used")

        override fun putInt(
            key: String,
            value: Int,
        ): SharedPreferences.Editor = error("not used")

        override fun putLong(
            key: String,
            value: Long,
        ): SharedPreferences.Editor = error("not used")

        override fun putFloat(
            key: String,
            value: Float,
        ): SharedPreferences.Editor = error("not used")

        override fun putBoolean(
            key: String,
            value: Boolean,
        ): SharedPreferences.Editor = error("not used")

        override fun remove(key: String): SharedPreferences.Editor = error("not used")

        override fun clear(): SharedPreferences.Editor = error("not used")

        override fun commit(): Boolean {
            commits += 1
            save()
            return true
        }

        override fun apply() {
            applies += 1
            save()
        }

        private fun save() {
            for ((key, value) in pending) {
                writes += key to value
                if (value != null) values[key] = value
            }
            pending.clear()
        }
    }
}
