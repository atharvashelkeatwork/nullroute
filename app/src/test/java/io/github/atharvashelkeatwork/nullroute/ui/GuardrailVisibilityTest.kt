package io.github.atharvashelkeatwork.nullroute.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guardrail rows show only while their setting is violated. */
class GuardrailVisibilityTest {

    @Test
    fun `private dns row hidden when private dns is off`() {
        assertFalse(GuardrailVisibility.privateDnsWarningVisible(privateDnsActive = false))
        assertTrue(GuardrailVisibility.privateDnsWarningVisible(privateDnsActive = true))
    }

    @Test
    fun `always-on hint hidden when auto-start is on`() {
        assertFalse(GuardrailVisibility.alwaysOnHintVisible(autoStartOnBoot = true))
        assertTrue(GuardrailVisibility.alwaysOnHintVisible(autoStartOnBoot = false))
    }

    @Test
    fun `chrome tip hidden once dismissed`() {
        assertFalse(GuardrailVisibility.chromeTipVisible(chromeTipDismissed = true))
        assertTrue(GuardrailVisibility.chromeTipVisible(chromeTipDismissed = false))
    }

    @Test
    fun `no conditional guardrail visible when every setting follows`() {
        assertFalse(
            GuardrailVisibility.anyConditionalVisible(
                privateDnsActive = false,
                autoStartOnBoot = true,
                chromeTipDismissed = true,
            ),
        )
    }

    @Test
    fun `a single violation makes its guardrail visible`() {
        assertTrue(
            GuardrailVisibility.anyConditionalVisible(
                privateDnsActive = true,
                autoStartOnBoot = true,
                chromeTipDismissed = true,
            ),
        )
        assertTrue(
            GuardrailVisibility.anyConditionalVisible(
                privateDnsActive = false,
                autoStartOnBoot = false,
                chromeTipDismissed = true,
            ),
        )
    }
}
