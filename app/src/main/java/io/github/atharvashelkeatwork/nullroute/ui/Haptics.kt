package io.github.atharvashelkeatwork.nullroute.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Calibrated tactile feedback for the "zero-jank" interactions.
 *
 * Uses the platform constants directly so the same call sites work on every
 * supported API level (newer constants are guarded).
 */
class Haptics(private val view: View) {

    fun toggleOn() = perform(HapticFeedbackConstants.TOGGLE_ON)

    fun toggleOff() = perform(HapticFeedbackConstants.TOGGLE_OFF)

    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    fun confirm() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        },
    )

    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
