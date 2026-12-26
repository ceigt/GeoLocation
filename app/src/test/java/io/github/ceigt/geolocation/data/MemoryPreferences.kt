package io.github.ceigt.geolocation.data

import android.content.SharedPreferences

internal class MemoryPreferences : SharedPreferences {
    private val values = mutableMapOf<String, Any>()
    var rejectWrites = false
    var updateMemoryOnFailure = false
    override fun getAll(): MutableMap<String, *> = values.toMutableMap()
    override fun contains(key: String?) = key in values
    override fun getBoolean(key: String?, defValue: Boolean) = values[key] as? Boolean ?: defValue
    override fun getLong(key: String?, defValue: Long) = values[key] as? Long ?: defValue
    override fun getInt(key: String?, defValue: Int) = values[key] as? Int ?: defValue
    override fun getFloat(key: String?, defValue: Float) = values[key] as? Float ?: defValue
    override fun getString(key: String?, defValue: String?) = values[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) =
        (values[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit() = object : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()
        override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value }
        override fun putLong(key: String, value: Long) = apply { changes[key] = value }
        override fun putInt(key: String, value: Int) = apply { changes[key] = value }
        override fun putFloat(key: String, value: Float) = apply { changes[key] = value }
        override fun putString(key: String, value: String?) = apply { changes[key] = value }
        override fun putStringSet(key: String, value: MutableSet<String>?) = apply { changes[key] = value?.toSet() }
        override fun remove(key: String) = apply { changes[key] = null }
        override fun clear() = apply { values.keys.forEach { changes[it] = null } }
        override fun commit(): Boolean {
            if (rejectWrites && !updateMemoryOnFailure) return false
            for ((key, value) in changes) if (value == null) values.remove(key) else values[key] = value
            return !rejectWrites
        }
        override fun apply() { commit() }
    }
}
