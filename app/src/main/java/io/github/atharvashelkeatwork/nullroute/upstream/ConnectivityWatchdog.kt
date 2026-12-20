package io.github.atharvashelkeatwork.nullroute.upstream

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Observable health of the DNS path.
 *
 * [failOpen] is set after [ConnectivityWatchdog.DEFAULT_FAILURE_THRESHOLD]
 * consecutive upstream failures so the VPN can stop capturing traffic instead
 * of blackholing the device. [filteringPaused] is set while a captive portal
 * is active, because portal logins must not be filtered.
 */
data class WatchdogState(
    val consecutiveFailures: Int = 0,
    val failOpen: Boolean = false,
    val captivePortalActive: Boolean = false,
) {
    val filteringPaused: Boolean get() = captivePortalActive
}

/**
 * Tracks upstream DNS health and captive-portal transitions.
 *
 * Blocked domains never touch the upstream, so [recordQueryOutcome] ignores
 * them entirely: a blocked query can neither trip nor reset fail-open.
 */
class ConnectivityWatchdog(
    private val failureThreshold: Int = DEFAULT_FAILURE_THRESHOLD,
) {
    init {
        require(failureThreshold > 0) { "failureThreshold must be positive" }
    }

    private val _state = MutableStateFlow(WatchdogState())
    val state: StateFlow<WatchdogState> = _state.asStateFlow()

    /** Records the outcome of one client query. Blocked queries are ignored. */
    fun recordQueryOutcome(blocked: Boolean, upstreamSucceeded: Boolean) {
        if (blocked) return
        if (upstreamSucceeded) onUpstreamSuccess() else onUpstreamFailure()
    }

    fun onUpstreamSuccess() {
        _state.update { it.copy(consecutiveFailures = 0, failOpen = false) }
    }

    fun onUpstreamFailure() {
        _state.update {
            val failures = it.consecutiveFailures + 1
            it.copy(
                consecutiveFailures = failures,
                failOpen = it.failOpen || failures >= failureThreshold,
            )
        }
    }

    fun onCaptivePortalDetected() {
        _state.update { it.copy(captivePortalActive = true) }
    }

    fun onNetworkValidated() {
        _state.update { it.copy(captivePortalActive = false) }
    }

    /** Keeps the current health; the next query outcome re-evaluates it. */
    fun onNetworkLost() = Unit

    fun reset() {
        _state.value = WatchdogState()
    }

    companion object {
        const val DEFAULT_FAILURE_THRESHOLD = 5
    }
}
