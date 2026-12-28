package io.github.atharvashelkeatwork.nullroute.ui

/**
 * Which dashboard guardrail rows are shown.
 *
 * A guardrail is a remedy for a setting that is not following the
 * protection setup, so it is only visible while that violation exists:
 * Private DNS on, auto-start off, or the Chrome tip not yet dismissed.
 * When every setting already matches, the section collapses to just
 * the "Start on boot" control itself (the one row needed to change
 * the setting, so it always stays visible). Pure and unit-testable.
 */
object GuardrailVisibility {

    /** Private DNS bypasses local filtering only while it is active. */
    fun privateDnsWarningVisible(privateDnsActive: Boolean): Boolean = privateDnsActive

    /**
     * The Always-on VPN hint is the fallback auto-connect path; once
     * "Start on boot" is on, the boot receiver already reconnects the
     * VPN after reboot/update and the hint is only noise.
     */
    fun alwaysOnHintVisible(autoStartOnBoot: Boolean): Boolean = !autoStartOnBoot

    /** The Chrome tip cannot be detected, so it shows until dismissed. */
    fun chromeTipVisible(chromeTipDismissed: Boolean): Boolean = !chromeTipDismissed

    /** True when at least one conditional guardrail row is violation-visible. */
    fun anyConditionalVisible(
        privateDnsActive: Boolean,
        autoStartOnBoot: Boolean,
        chromeTipDismissed: Boolean,
    ): Boolean =
        privateDnsWarningVisible(privateDnsActive) ||
            alwaysOnHintVisible(autoStartOnBoot) ||
            chromeTipVisible(chromeTipDismissed)
}
