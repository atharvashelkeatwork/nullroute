package com.adshield.app.youtube

/**
 * Read-only view of one node in the YouTube accessibility tree.
 *
 * The accessibility service adapts [android.view.accessibility.AccessibilityNodeInfo]
 * to this interface, which keeps [YouTubeAdSkipController] a pure-Kotlin state
 * machine that unit tests can drive without an emulator.
 */
interface YouTubeUiNode {
    val viewId: String?
    val text: String?
    val contentDescription: String?
    val clickable: Boolean
}

/** What the controller wants the accessibility service to do for one snapshot. */
data class YouTubeAdOutcome(
    /** Skip button to click, or null when there is nothing to click right now. */
    val skipNode: YouTubeUiNode? = null,
    /** Mute the media stream (the service saves the exact volume first). */
    val mute: Boolean = false,
    /** Restore the volume saved before the first mute. */
    val restoreVolume: Boolean = false,
    /** Whether an ad is currently playing according to the snapshot. */
    val adPlaying: Boolean = false,
) {
    val isEmpty: Boolean get() = skipNode == null && !mute && !restoreVolume
}

/**
 * Pure state machine behind [YouTubeAdSkipAccessibilityService].
 *
 * It debounces skip clicks (>= [minSkipIntervalMs], 750ms by default), tracks
 * whether the volume was muted so it is restored exactly once, and respects the
 * user's auto-skip/auto-mute opt-ins on every snapshot.
 */
class YouTubeAdSkipController(
    private val minSkipIntervalMs: Long = DEFAULT_MIN_SKIP_INTERVAL_MS,
) {

    private var lastSkipClickAtMs: Long? = null
    private var muted = false

    /** True while the controller believes the media stream is muted by us. */
    val isMuted: Boolean get() = muted

    fun onNodes(
        nowMs: Long,
        nodes: List<YouTubeUiNode>,
        autoSkip: Boolean,
        autoMute: Boolean,
    ): YouTubeAdOutcome {
        val adPlaying = YouTubeAdNodeMatcher.isAdPlaying(nodes)

        var skipNode: YouTubeUiNode? = null
        if (autoSkip) {
            val candidates = nodes.filter(YouTubeAdNodeMatcher::isSkipButton)
            val target = candidates.firstOrNull { it.clickable } ?: candidates.firstOrNull()
            if (target != null && skipAllowed(nowMs)) {
                lastSkipClickAtMs = nowMs
                skipNode = target
            }
        }

        val mute = adPlaying && autoMute && !muted
        val restore = muted && (!adPlaying || !autoMute)
        if (mute) muted = true
        if (restore) muted = false

        return YouTubeAdOutcome(
            skipNode = skipNode,
            mute = mute,
            restoreVolume = restore,
            adPlaying = adPlaying,
        )
    }

    /**
     * Called when YouTube is no longer in front. Restores the saved volume and
     * resets the skip debounce so returning to YouTube clicks immediately.
     */
    fun onLeftYouTube(): YouTubeAdOutcome {
        lastSkipClickAtMs = null
        if (!muted) return YouTubeAdOutcome()
        muted = false
        return YouTubeAdOutcome(restoreVolume = true)
    }

    /** Forgets all state without emitting actions (used when the service dies). */
    fun reset() {
        lastSkipClickAtMs = null
        muted = false
    }

    private fun skipAllowed(nowMs: Long): Boolean {
        val last = lastSkipClickAtMs ?: return true
        return nowMs - last >= minSkipIntervalMs
    }

    companion object {
        const val DEFAULT_MIN_SKIP_INTERVAL_MS = 750L
    }
}
