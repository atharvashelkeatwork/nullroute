package io.github.atharvashelkeatwork.nullroute.filter

import android.content.Context

/** Which remote lists are enabled plus their last successful update metadata. */
class FilterListPreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var enabledIds: Set<String>
        // `null` means "never configured": start with the high-coverage
        // defaults. An explicitly stored empty set still means "none".
        get() = prefs.getStringSet(KEY_ENABLED, null)?.toSet()
            ?: FilterListCatalog.DEFAULT_ENABLED
        set(value) = prefs.edit().putStringSet(KEY_ENABLED, value.toSet()).apply()

    fun isEnabled(id: String): Boolean = id in enabledIds

    fun setEnabled(id: String, enabled: Boolean) {
        enabledIds = if (enabled) enabledIds + id else enabledIds - id
    }

    fun lastUpdated(id: String): Long = prefs.getLong(keyUpdated(id), 0L)

    fun ruleCount(id: String): Int = prefs.getInt(keyCount(id), 0)

    fun recordInstall(id: String, timestampMillis: Long, ruleCount: Int) {
        prefs.edit()
            .putLong(keyUpdated(id), timestampMillis)
            .putInt(keyCount(id), ruleCount)
            .apply()
    }

    private fun keyUpdated(id: String) = "updated_$id"
    private fun keyCount(id: String) = "count_$id"

    companion object {
        const val NAME = "nullroute_filter_lists"
        private const val KEY_ENABLED = "enabled_ids"
    }
}
