package io.github.atharvashelkeatwork.nullroute.upstream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityWatchdogTest {

    @Test
    fun `starts healthy`() {
        val state = ConnectivityWatchdog().state.value
        assertEquals(0, state.consecutiveFailures)
        assertFalse(state.failOpen)
        assertFalse(state.filteringPaused)
    }

    @Test
    fun `trips fail-open only after five consecutive failures`() {
        val watchdog = ConnectivityWatchdog()
        repeat(4) { watchdog.onUpstreamFailure() }
        assertFalse(watchdog.state.value.failOpen)
        assertEquals(4, watchdog.state.value.consecutiveFailures)

        watchdog.onUpstreamFailure()
        assertTrue(watchdog.state.value.failOpen)
        assertEquals(5, watchdog.state.value.consecutiveFailures)

        watchdog.onUpstreamFailure()
        assertTrue(watchdog.state.value.failOpen)
        assertEquals(6, watchdog.state.value.consecutiveFailures)
    }

    @Test
    fun `a success resets failures and fail-open`() {
        val watchdog = ConnectivityWatchdog()
        repeat(5) { watchdog.onUpstreamFailure() }
        assertTrue(watchdog.state.value.failOpen)

        watchdog.onUpstreamSuccess()

        assertEquals(0, watchdog.state.value.consecutiveFailures)
        assertFalse(watchdog.state.value.failOpen)
    }

    @Test
    fun `blocked domains never affect upstream health`() {
        val watchdog = ConnectivityWatchdog()
        repeat(20) { watchdog.recordQueryOutcome(blocked = true, upstreamSucceeded = false) }

        assertEquals(0, watchdog.state.value.consecutiveFailures)
        assertFalse(watchdog.state.value.failOpen)

        repeat(5) { watchdog.recordQueryOutcome(blocked = false, upstreamSucceeded = false) }
        assertTrue(watchdog.state.value.failOpen)
    }

    @Test
    fun `captive portal pauses filtering until the network is validated`() {
        val watchdog = ConnectivityWatchdog()
        assertFalse(watchdog.state.value.filteringPaused)

        watchdog.onCaptivePortalDetected()
        assertTrue(watchdog.state.value.captivePortalActive)
        assertTrue(watchdog.state.value.filteringPaused)

        watchdog.onNetworkValidated()
        assertFalse(watchdog.state.value.captivePortalActive)
        assertFalse(watchdog.state.value.filteringPaused)
    }

    @Test
    fun `captive portal state is independent of upstream failures`() {
        val watchdog = ConnectivityWatchdog()
        repeat(5) { watchdog.onUpstreamFailure() }
        watchdog.onCaptivePortalDetected()

        assertTrue(watchdog.state.value.failOpen)
        assertTrue(watchdog.state.value.filteringPaused)

        watchdog.onUpstreamSuccess()
        assertFalse(watchdog.state.value.failOpen)
        assertTrue(watchdog.state.value.filteringPaused)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `threshold must be positive`() {
        ConnectivityWatchdog(failureThreshold = 0)
    }

    @Test
    fun `reset returns to the initial state`() {
        val watchdog = ConnectivityWatchdog()
        repeat(5) { watchdog.onUpstreamFailure() }
        watchdog.onCaptivePortalDetected()
        watchdog.reset()
        assertEquals(WatchdogState(), watchdog.state.value)
    }
}
