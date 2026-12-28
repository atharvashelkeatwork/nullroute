package io.github.atharvashelkeatwork.nullroute.vpn

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards the reboot auto-start semantics of [VpnBootReceiver]. */
class BootStartPolicyTest {

    @Test
    fun `boot with opt-in enabled starts protection`() {
        assertEquals(
            BootDecision.START,
            BootStartPolicy.shouldAutoStart(
                action = Intent.ACTION_BOOT_COMPLETED,
                autoStartOnBoot = true,
                pausedByUser = false,
            ),
        )
    }

    @Test
    fun `boot clears a stale pause from before the reboot`() {
        assertEquals(
            BootDecision.START_AND_CLEAR_PAUSE,
            BootStartPolicy.shouldAutoStart(
                action = Intent.ACTION_BOOT_COMPLETED,
                autoStartOnBoot = true,
                pausedByUser = true,
            ),
        )
    }

    @Test
    fun `boot without opt-in does nothing`() {
        assertEquals(
            BootDecision.IGNORE,
            BootStartPolicy.shouldAutoStart(
                action = Intent.ACTION_BOOT_COMPLETED,
                autoStartOnBoot = false,
                pausedByUser = false,
            ),
        )
    }

    @Test
    fun `app update and quickboot also reconnect automatically`() {
        assertEquals(
            BootDecision.START,
            BootStartPolicy.shouldAutoStart(
                action = Intent.ACTION_MY_PACKAGE_REPLACED,
                autoStartOnBoot = true,
                pausedByUser = false,
            ),
        )
        assertEquals(
            BootDecision.START_AND_CLEAR_PAUSE,
            BootStartPolicy.shouldAutoStart(
                action = BootStartPolicy.ACTION_QUICKBOOT_POWERON,
                autoStartOnBoot = true,
                pausedByUser = true,
            ),
        )
    }

    @Test
    fun `explicit auto-start off blocks every reconnect trigger`() {
        for (action in BootStartPolicy.AUTO_START_ACTIONS) {
            assertEquals(
                BootDecision.IGNORE,
                BootStartPolicy.shouldAutoStart(
                    action = action,
                    autoStartOnBoot = false,
                    pausedByUser = false,
                ),
            )
        }
    }

    @Test
    fun `non-boot broadcasts are ignored`() {
        assertEquals(
            BootDecision.IGNORE,
            BootStartPolicy.shouldAutoStart(
                action = Intent.ACTION_USER_UNLOCKED,
                autoStartOnBoot = true,
                pausedByUser = false,
            ),
        )
        assertEquals(
            BootDecision.IGNORE,
            BootStartPolicy.shouldAutoStart(
                action = null,
                autoStartOnBoot = true,
                pausedByUser = false,
            ),
        )
    }
}
