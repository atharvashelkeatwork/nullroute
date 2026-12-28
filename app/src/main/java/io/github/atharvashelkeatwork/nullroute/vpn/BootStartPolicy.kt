package io.github.atharvashelkeatwork.nullroute.vpn

import android.content.Intent

/** What [VpnBootReceiver] should do for a boot broadcast. */
enum class BootDecision {
    /** Ignore this broadcast (not a boot event or auto-start is disabled). */
    IGNORE,

    /** Start protection using the persisted preferences. */
    START,

    /** Start protection and clear a stale per-session user pause. */
    START_AND_CLEAR_PAUSE,
}

/**
 * Pure decision logic for boot auto-start, kept independent of Android context
 * so the reboot behaviour can be verified by JVM unit tests.
 *
 * A user pause lasts for the current boot session only: after a reboot, an
 * explicit "Start on boot" opt-in is authoritative and must not be silently
 * cancelled by a pause flag left over from before the reboot.
 */
object BootStartPolicy {

    /** Boot-like events after which protection must reconnect by itself. */
    val AUTO_START_ACTIONS: Set<String> = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        ACTION_QUICKBOOT_POWERON,
    )

    fun shouldAutoStart(
        action: String?,
        autoStartOnBoot: Boolean,
        pausedByUser: Boolean,
    ): BootDecision = when {
        action !in AUTO_START_ACTIONS -> BootDecision.IGNORE
        !autoStartOnBoot -> BootDecision.IGNORE
        pausedByUser -> BootDecision.START_AND_CLEAR_PAUSE
        else -> BootDecision.START
    }

    const val ACTION_QUICKBOOT_POWERON: String = "android.intent.action.QUICKBOOT_POWERON"
}
