package io.github.atharvashelkeatwork.nullroute.vpn

import io.github.atharvashelkeatwork.nullroute.upstream.WatchdogState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Why protection is not currently filtering traffic. */
enum class PauseReason {
    /** The user pressed Pause. */
    USER,

    /** A captive portal is active; queries are forwarded unfiltered. */
    CAPTIVE_PORTAL,

    /** Every upstream failed five times in a row; the TUN was torn down. */
    UPSTREAM_FAILURE,
}

/**
 * Observable protection status and live query counters.
 *
 * Blocked and allowed counters only include queries that actually reached a
 * decision; failed upstream queries are counted separately so the dashboard
 * can show a degraded state without inflating "allowed".
 */
data class VpnStatus(
    val running: Boolean = false,
    val starting: Boolean = false,
    val activationFailed: Boolean = false,
    val paused: Boolean = false,
    val pauseReason: PauseReason? = null,
    val captivePortalActive: Boolean = false,
    val failOpen: Boolean = false,
    val privateDnsActive: Boolean = false,
    val activeRuleCount: Int = 0,
    /** Last IPv4 resolved by local split-DNS, shown in the dashboard card. */
    val localResolvedIp: String? = null,
    val blockedQueries: Long = 0,
    val allowedQueries: Long = 0,
    val failedQueries: Long = 0,
) {
    val totalQueries: Long get() = blockedQueries + allowedQueries + failedQueries

    /**
     * Copy with live counters zeroed. Two statuses that differ only in counters
     * compare equal after this, so Compose `derivedStateOf` can skip whole-tree
     * recomposition on every DNS query.
     */
    fun withoutCounters(): VpnStatus = copy(blockedQueries = 0, allowedQueries = 0, failedQueries = 0)
}

/** Thread-safe holder shared by the VPN service, tile and UI. */
class VpnStatusHolder {

    private val _status = MutableStateFlow(VpnStatus())
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    /** The tunnel is being established; the UI shows real progress, not an optimistic guess. */
    fun onStarting() {
        _status.update {
            it.copy(starting = true, activationFailed = false, paused = false, pauseReason = null)
        }
    }

    fun onStarted() {
        _status.update {
            it.copy(
                running = true,
                starting = false,
                activationFailed = false,
                paused = false,
                pauseReason = null,
            )
        }
    }

    fun onStopped() {
        _status.update {
            it.copy(
                running = false,
                starting = false,
                activationFailed = false,
                paused = false,
                pauseReason = null,
            )
        }
    }

    /** The tunnel could not be created (missing consent, another VPN, boot race). */
    fun onStartFailed() {
        _status.update {
            it.copy(running = false, starting = false, activationFailed = true)
        }
    }

    fun onPaused(reason: PauseReason) {
        _status.update { it.copy(paused = true, starting = false, pauseReason = reason) }
    }

    fun onResumed() {
        _status.update { it.copy(paused = false, starting = false, pauseReason = null) }
    }

    fun onWatchdogState(state: WatchdogState) {
        _status.update {
            it.copy(
                captivePortalActive = state.captivePortalActive,
                failOpen = state.failOpen,
            )
        }
    }

    fun onPrivateDnsState(active: Boolean) {
        _status.update { it.copy(privateDnsActive = active) }
    }

    fun onRuleCount(count: Int) {
        _status.update { it.copy(activeRuleCount = count) }
    }

    fun onLocalResolvedIp(ip: String?) {
        _status.update { it.copy(localResolvedIp = ip) }
    }

    fun recordBlocked() {
        _status.update { it.copy(blockedQueries = it.blockedQueries + 1) }
    }

    fun recordAllowed() {
        _status.update { it.copy(allowedQueries = it.allowedQueries + 1) }
    }

    fun recordFailed() {
        _status.update { it.copy(failedQueries = it.failedQueries + 1) }
    }

    fun resetCounters() {
        _status.update { it.copy(blockedQueries = 0, allowedQueries = 0, failedQueries = 0) }
    }
}

/** Process-wide status, read by the dashboard, tile and notification. */
object VpnStatusRepository {
    val holder: VpnStatusHolder = VpnStatusHolder()
}
