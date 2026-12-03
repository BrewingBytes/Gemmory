package com.brewingbytes.gemmory.storage

import platform.Foundation.NSNumber
import platform.Foundation.NSUserDefaults
import kotlin.concurrent.AtomicReference

/**
 * [KeyValueStore] over one `NSUserDefaults` suite per [StorageLayout.Prefs] file (iOS Stage 2, eng D7): the same file
 * names and keys as Android's SharedPreferences, so the `PrefsKeysTest` golden holds on both. Like SharedPreferences it
 * keeps the file's values in memory, read once, and writes each edit through; reads and edits may come from any thread.
 *
 * Only the suite's own values are read (its persistent domain), never the global domain's that `objectForKey` also
 * searches, so a key of ours can't pick up a system value of the same name.
 */
class DefaultsStore(override val name: String, private val suite: String = SUITE_PREFIX + name) : KeyValueStore {
    private val defaults = NSUserDefaults(suiteName = suite)

    private val values = AtomicReference(read())

    private fun read(): Map<String, Any> =
        NSUserDefaults.standardUserDefaults.persistentDomainForName(suite).orEmpty()
            .mapNotNull { (k, v) -> (k as? String)?.let { key -> v?.let { key to it } } }
            .toMap()

    override val keys: Set<String> get() = values.value.keys

    override fun contains(key: String): Boolean = key in values.value

    override fun getBoolean(key: String, default: Boolean): Boolean = when (val v = values.value[key]) {
        is Boolean -> v
        is NSNumber -> v.boolValue
        else -> default
    }

    override fun getInt(key: String, default: Int): Int = when (val v = values.value[key]) {
        is Int -> v
        is NSNumber -> v.intValue
        else -> default
    }

    override fun getLong(key: String, default: Long): Long = when (val v = values.value[key]) {
        is Long -> v
        is Int -> v.toLong()
        is NSNumber -> v.longLongValue
        else -> default
    }

    override fun getString(key: String, default: String?): String? = values.value[key] as? String ?: default

    override fun getStringSet(key: String, default: Set<String>?): Set<String>? = when (val v = values.value[key]) {
        is Set<*> -> v.filterIsInstance<String>().toSet()
        is List<*> -> v.filterIsInstance<String>().toSet()
        else -> default
    }

    /** [commit] has nothing more to wait for: the suite writes through, and the system saves it before the app ends. */
    override fun edit(commit: Boolean, block: KeyValueStore.Editor.() -> Unit) {
        val editor = Editor().apply(block)
        while (true) {
            val before = values.value
            val after = editor.applyTo(before)
            if (values.compareAndSet(before, after)) break
        }
        if (editor.clear) {
            NSUserDefaults.standardUserDefaults.removePersistentDomainForName(suite)
        }
        for ((key, value) in editor.puts) {
            when (value) {
                null -> defaults.removeObjectForKey(key)
                // A set is stored as a sorted array: a plist has no sets.
                is Set<*> -> defaults.setObject(value.map { it as String }.sorted(), key)
                else -> defaults.setObject(value, key)
            }
        }
    }

    private class Editor : KeyValueStore.Editor {
        /** Each key's new value in order, null to remove it; applied after [clear], as SharedPreferences does. */
        val puts = LinkedHashMap<String, Any?>()
        var clear = false

        override fun putBoolean(key: String, value: Boolean) = apply { puts[key] = value }

        override fun putInt(key: String, value: Int) = apply { puts[key] = value }

        override fun putLong(key: String, value: Long) = apply { puts[key] = value }

        override fun putString(key: String, value: String?) = apply { puts[key] = value }

        override fun putStringSet(key: String, value: Set<String>?) = apply { puts[key] = value?.toSet() }

        override fun remove(key: String) = apply { puts[key] = null }

        override fun clear() = apply { clear = true }

        fun applyTo(before: Map<String, Any>): Map<String, Any> {
            val next = if (clear) mutableMapOf() else before.toMutableMap()
            for ((key, value) in puts) if (value == null) next.remove(key) else next[key] = value
            return next
        }
    }

    companion object {
        /** Each file's suite is named after it, under the app's own prefix. */
        const val SUITE_PREFIX = "com.brewingbytes.gemmory."
    }
}
