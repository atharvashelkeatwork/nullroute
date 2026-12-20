package com.adshield.app.youtube

import com.adshield.app.filter.DomainFilterEngine
import java.net.URI

/**
 * Decides whether a request from the built-in YouTube WebView should be
 * answered with an empty `204` instead of being fetched.
 *
 * Order matters:
 * 1. Video delivery hosts ([PLAYBACK_HOSTS]) are never blocked - breaking
 *    `googlevideo.com` would stop playback entirely.
 * 2. Known ad/tracker hosts are blocked.
 * 3. Ad endpoints on otherwise-legitimate hosts are blocked by path marker
 *    (`youtube.com/pagead/...`, `/get_midroll_info`, ...).
 * 4. Finally the DNS [DomainFilterEngine] is consulted, so remote/user lists
 *    also apply inside the tab.
 *
 * Unparseable or relative URLs fail open: the WebView is never left blank
 * because of a malformed request.
 */
object YouTubeUrlFilter {

    /** Ad and tracking hosts; entries also cover their subdomains. */
    private val AD_HOSTS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "adservice.google.com",
        "2mdn.net",
        "moatads.com",
        "adsafeprotected.com",
        "scorecardresearch.com",
    )

    /** Path fragments used by YouTube's ad endpoints. */
    private val AD_PATH_MARKERS = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/ad",
        "/ptracking",
        "/get_midroll_info",
        "/ad_break",
        "/adunit",
        "/companion_ad",
        "/ads/",
    )

    /** Media delivery hosts that must always be reachable. */
    private val PLAYBACK_HOSTS = listOf(
        "googlevideo.com",
        "ytimg.com",
    )

    fun shouldBlock(rawUrl: String, domainEngine: DomainFilterEngine? = null): Boolean {
        val url = parse(rawUrl) ?: return false
        val host = url.host

        if (matchesHost(host, PLAYBACK_HOSTS)) return false
        if (matchesHost(host, AD_HOSTS)) return true
        if (AD_PATH_MARKERS.any { url.path.contains(it, ignoreCase = true) }) return true
        if (domainEngine != null && domainEngine.isBlocked(host)) return true
        return false
    }

    /** True when [host] is one of the essential video/thumbnail delivery hosts. */
    fun isPlaybackHost(host: String): Boolean = matchesHost(host.lowercase(), PLAYBACK_HOSTS)

    private data class ParsedUrl(val host: String, val path: String)

    private fun parse(rawUrl: String): ParsedUrl? {
        if (rawUrl.isBlank()) return null
        val uri = try {
            URI(rawUrl.trim())
        } catch (_: Exception) {
            return null
        }
        val host = uri.host?.lowercase()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        return ParsedUrl(host, uri.path ?: "")
    }

    private fun matchesHost(host: String, suffixes: List<String>): Boolean =
        suffixes.any { suffix -> host == suffix || host.endsWith(".$suffix") }
}
