package com.adshield.app.youtube

/**
 * Recognises YouTube's ad UI from accessibility nodes.
 *
 * View ids arrive fully qualified (`com.google.android.youtube:id/ad_badge`), so
 * every id is reduced to its last segment before matching. Everything here is
 * case-insensitive and null-safe.
 */
object YouTubeAdNodeMatcher {

    private val SKIP_VIEW_IDS = setOf(
        "skip_ad_button",
        "skip_ad_button_text",
        "skip_ad_button_container",
    )

    private val STRONG_AD_VIEW_IDS = setOf(
        "ad_progress_text",
        "ad_badge",
        "ad_badge_text",
        "ad_duration_remaining",
        "ad_countdown_text",
    )

    private val SKIP_LABELS = setOf("skip", "skip ad", "skip ads")

    private val AD_COUNTDOWN =
        Regex("(ad|advertisement)\\s*[·•-]?\\s*\\d{1,2}:\\d{2}", RegexOption.IGNORE_CASE)
    private val BARE_COUNTDOWN = Regex("\\d{1,2}:\\d{2}")

    /** Last segment of a resource id, lowercased, or null when absent. */
    fun normalizeViewId(raw: String?): String? {
        val id = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return id.substringAfterLast('/').substringAfterLast(':').lowercase().takeIf { it.isNotEmpty() }
    }

    fun isSkipButton(node: YouTubeUiNode): Boolean {
        val id = normalizeViewId(node.viewId)
        if (id != null && id in SKIP_VIEW_IDS) return true
        return labels(node).any { label -> label in SKIP_LABELS || label.startsWith("skip ad") }
    }

    /**
     * Strong marker: only shown while an ad is actually playing in the player
     * (progress text, ad badge, "Ad · 0:15" countdown, ad-scoped countdown).
     */
    fun isStrongAdMarker(node: YouTubeUiNode): Boolean {
        val id = normalizeViewId(node.viewId)
        if (id != null && id in STRONG_AD_VIEW_IDS) return true

        val text = node.text?.trim()?.lowercase() ?: return false
        if (AD_COUNTDOWN.matches(text)) return true
        // A bare countdown is only an ad when the node itself is ad-scoped;
        // otherwise it is an ordinary video timestamp.
        return id != null && id.startsWith("ad_") && BARE_COUNTDOWN.matches(text)
    }

    /**
     * Weak marker: "Sponsored" also labels promoted cards in the home feed, so
     * it only counts as an ad when a skip button or strong marker is present.
     */
    fun isSponsoredMarker(node: YouTubeUiNode): Boolean =
        labels(node).any { it == "sponsored" || it.startsWith("sponsored ") }

    fun isAdPlaying(nodes: List<YouTubeUiNode>): Boolean {
        if (nodes.any(::isStrongAdMarker)) return true
        val sponsored = nodes.any(::isSponsoredMarker)
        return sponsored && nodes.any(::isSkipButton)
    }

    private fun labels(node: YouTubeUiNode): List<String> =
        listOfNotNull(node.text, node.contentDescription)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
}
