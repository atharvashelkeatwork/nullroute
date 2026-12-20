package com.adshield.app.youtube

import android.content.Context

/**
 * Companion settings shared by the Dashboard card, the YouTube tab and the
 * accessibility service: auto-skip and auto-mute opt-ins.
 */
class YouTubePreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var autoSkipEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP, value).apply()

    var autoMuteEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_MUTE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_MUTE, value).apply()

    companion object {
        const val NAME = "adshield_youtube"
        const val ACCESSIBILITY_SERVICE_CLASS =
            "com.adshield.app.youtube.YouTubeAdSkipAccessibilityService"

        private const val KEY_AUTO_SKIP = "auto_skip"
        private const val KEY_AUTO_MUTE = "auto_mute"
    }
}
