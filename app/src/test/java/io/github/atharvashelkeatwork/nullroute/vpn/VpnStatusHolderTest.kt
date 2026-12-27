package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.upstream.WatchdogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnStatusHolderTest {

    private val holder = VpnStatusHolder()

    @Test
    fun `starts stopped with zero counters`() {
        val status = holder.status.value
        assertFalse(status.running)
        assertFalse(status.paused)
        assertNull(status.pauseReason)
        assertEquals(0, status.totalQueries)
    }

    @Test
    fun `start and stop toggle running`() {
        holder.onStarted()
        assertTrue(holder.status.value.running)

        holder.onStopped()
        assertFalse(holder.status.value.running)
    }

    @Test
    fun `pause records the reason and resume clears it`() {
        holder.onStarted()
        holder.onPaused(PauseReason.USER)
        assertTrue(holder.status.value.paused)
        assertEquals(PauseReason.USER, holder.status.value.pauseReason)

        holder.onResumed()
        assertFalse(holder.status.value.paused)
        assertNull(holder.status.value.pauseReason)
    }

    @Test
    fun `query counters are tracked independently`() {
        holder.recordBlocked()
        holder.recordBlocked()
        holder.recordAllowed()
        holder.recordFailed()

        val status = holder.status.value
        assertEquals(2, status.blockedQueries)
        assertEquals(1, status.allowedQueries)
        assertEquals(1, status.failedQueries)
        assertEquals(4, status.totalQueries)

        holder.resetCounters()
        assertEquals(0, holder.status.value.totalQueries)
        assertEquals(0, holder.status.value.blockedQueries)
    }

    @Test
    fun `watchdog state is mirrored for the dashboard`() {
        holder.onWatchdogState(
            WatchdogState(consecutiveFailures = 5, failOpen = true, captivePortalActive = true),
        )

        val status = holder.status.value
        assertTrue(status.failOpen)
        assertTrue(status.captivePortalActive)
    }

    @Test
    fun `private dns state is exposed for the warning banner`() {
        holder.onPrivateDnsState(true)
        assertTrue(holder.status.value.privateDnsActive)

        holder.onPrivateDnsState(false)
        assertFalse(holder.status.value.privateDnsActive)
    }

    @Test
    fun `counters survive a pause and stop`() {
        holder.recordBlocked()
        holder.onPaused(PauseReason.UPSTREAM_FAILURE)
        holder.onStopped()

        assertEquals(1, holder.status.value.blockedQueries)
    }

    @Test
    fun `starting is exposed until the tunnel is up or fails`() {
        holder.onStarting()
        assertTrue(holder.status.value.starting)
        assertFalse(holder.status.value.running)
        assertFalse(holder.status.value.activationFailed)

        holder.onStarted()
        assertFalse(holder.status.value.starting)
        assertTrue(holder.status.value.running)
    }

    @Test
    fun `withoutCounters makes counter-only changes compare equal`() {
        holder.onStarted()
        holder.recordBlocked()
        holder.recordAllowed()
        holder.recordFailed()

        val structural = holder.status.value.withoutCounters()
        assertEquals(0L, structural.blockedQueries)
        assertEquals(0L, structural.allowedQueries)
        assertEquals(0L, structural.failedQueries)
        assertTrue(structural.running)

        holder.recordBlocked()
        assertEquals(structural, holder.status.value.withoutCounters())
    }

    @Test
    fun `start failure clears starting and reports activationFailed`() {
        holder.onStarting()
        holder.onStartFailed()

        val status = holder.status.value
        assertFalse(status.starting)
        assertFalse(status.running)
        assertTrue(status.activationFailed)

        holder.onStarting()
        assertFalse(holder.status.value.activationFailed)
    }
}
