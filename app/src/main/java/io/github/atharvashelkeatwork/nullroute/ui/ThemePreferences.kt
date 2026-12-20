package io.github.atharvashelkeatwork.nullroute.ui

import android.content.Context

/** Persists the [ThemeMode] choice across launches. */
class ThemePreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() = ThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null))
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.name).apply()

    companion object {
        const val NAME = "nullroute_ui"
        const val KEY_THEME_MODE = "theme_mode"
    }
}
