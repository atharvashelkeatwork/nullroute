package com.adshield.app.youtube

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Reads whether our accessibility service is enabled, using the flattened
 * `package/class` strings Android keeps in secure settings.
 */
object AccessibilityServiceState {

    fun isEnabled(context: Context, serviceClassName: String): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        )
        return AccessibilityServiceMatcher.matches(
            enabledServices = enabled,
            packageName = context.packageName,
            className = serviceClassName,
        )
    }

    fun openSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** Pure parsing of `ENABLED_ACCESSIBILITY_SERVICES` (`pkg/.Cls:pkg/Cls:...`). */
object AccessibilityServiceMatcher {

    fun matches(enabledServices: String?, packageName: String, className: String): Boolean {
        if (enabledServices.isNullOrBlank()) return false
        val target = "$packageName/$className"
        return enabledServices.split(':').any { normalize(it) == target }
    }

    fun normalize(flattened: String): String? {
        val packageName = flattened.substringBefore('/', "")
        var className = flattened.substringAfter('/', "")
        if (packageName.isEmpty() || className.isEmpty()) return null
        if (className.startsWith('.')) className = packageName + className
        return "$packageName/$className"
    }
}
