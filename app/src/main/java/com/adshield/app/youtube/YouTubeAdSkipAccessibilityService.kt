package com.adshield.app.youtube

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * YouTube-only accessibility service implementing the official-app companion.
 *
 * The service is scoped to `com.google.android.youtube` by
 * `res/xml/youtube_ad_skip_service_config.xml`, and re-checks the package before
 * touching the tree as defence in depth. All decision making lives in the
 * pure-Kotlin [YouTubeAdSkipController]; this class only adapts Android nodes,
 * performs clicks and saves/restores the exact media volume.
 */
class YouTubeAdSkipAccessibilityService : AccessibilityService() {

    private val controller = YouTubeAdSkipController()
    private var preferences: YouTubePreferences? = null
    private var audioManager: AudioManager? = null

    /** Media volume captured before the first mute; null while not muted. */
    private var savedVolume: Int? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferences = YouTubePreferences(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        if (event.packageName?.toString() != YOUTUBE_PACKAGE) {
            dispatch(controller.onLeftYouTube())
            return
        }

        val root = rootInActiveWindow
        if (root == null || root.packageName?.toString() != YOUTUBE_PACKAGE) {
            dispatch(controller.onLeftYouTube())
            return
        }

        val prefs = preferences ?: YouTubePreferences(this).also { preferences = it }
        dispatch(
            controller.onNodes(
                nowMs = SystemClock.uptimeMillis(),
                nodes = collectNodes(root),
                autoSkip = prefs.autoSkipEnabled,
                autoMute = prefs.autoMuteEnabled,
            ),
        )
    }

    override fun onInterrupt() {
        dispatch(controller.onLeftYouTube())
    }

    override fun onDestroy() {
        dispatch(controller.onLeftYouTube())
        super.onDestroy()
    }

    private fun dispatch(outcome: YouTubeAdOutcome) {
        outcome.skipNode?.let(::click)
        if (outcome.mute) mute()
        if (outcome.restoreVolume) restoreVolume()
    }

    /** Clicks the node, climbing to a clickable ancestor when necessary. */
    private fun click(node: YouTubeUiNode) {
        var info: AccessibilityNodeInfo? = (node as? AccessibilityUiNode)?.info
        var depth = 0
        while (info != null && depth < MAX_CLICK_ANCESTOR_DEPTH) {
            if (info.isClickable && info.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            info = info.parent
            depth++
        }
    }

    private fun mute() {
        if (savedVolume != null) return
        val manager = audioManager ?: return
        val current = runCatching { manager.getStreamVolume(AudioManager.STREAM_MUSIC) }
            .getOrNull() ?: return
        savedVolume = current
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
    }

    private fun restoreVolume() {
        val volume = savedVolume ?: return
        savedVolume = null
        val manager = audioManager ?: return
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0) }
    }

    /** Bounded breadth-first walk; a runaway tree can never block the main thread. */
    private fun collectNodes(root: AccessibilityNodeInfo): List<YouTubeUiNode> {
        val nodes = ArrayList<YouTubeUiNode>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty() && nodes.size < MAX_NODES) {
            val node = queue.removeFirst()
            nodes.add(AccessibilityUiNode(node))
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(queue::addLast)
            }
        }
        return nodes
    }

    /** Adapter from an Android node to the controller's pure interface. */
    private class AccessibilityUiNode(val info: AccessibilityNodeInfo) : YouTubeUiNode {
        override val viewId: String? get() = info.viewIdResourceName
        override val text: String? get() = info.text?.toString()
        override val contentDescription: String? get() = info.contentDescription?.toString()
        override val clickable: Boolean get() = info.isClickable
    }

    companion object {
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val MAX_NODES = 400
        private const val MAX_CLICK_ANCESTOR_DEPTH = 4
    }
}
