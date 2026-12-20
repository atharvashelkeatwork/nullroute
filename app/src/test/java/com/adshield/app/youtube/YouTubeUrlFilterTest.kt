package com.adshield.app.youtube

import com.adshield.app.filter.DomainFilterEngine
import com.adshield.app.filter.FilterRuleSet
import com.adshield.app.filter.ImmutableSafeAllowlist
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeUrlFilterTest {

    private fun engine(
        blocklist: List<String> = emptyList(),
        userBlocklist: List<String> = emptyList(),
        userAllowlist: List<String> = emptyList(),
        safeAllowlist: ImmutableSafeAllowlist = ImmutableSafeAllowlist.EMPTY,
    ) = DomainFilterEngine(
        FilterRuleSet(
            safeAllowlist = safeAllowlist,
            blocklistRules = blocklist,
            userBlocklistRules = userBlocklist,
            userAllowlistRules = userAllowlist,
        ),
    )

    @Test
    fun `blocks doubleclick hosts and subdomains`() {
        assertTrue(YouTubeUrlFilter.shouldBlock("https://doubleclick.net/pixel"))
        assertTrue(YouTubeUrlFilter.shouldBlock("https://ad.doubleclick.net/ddm/ad"))
    }

    @Test
    fun `blocks googlesyndication and googleadservices`() {
        assertTrue(YouTubeUrlFilter.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(YouTubeUrlFilter.shouldBlock("https://www.googleadservices.com/pagead/conversion"))
    }

    @Test
    fun `blocks YouTube ad endpoints by path`() {
        assertTrue(YouTubeUrlFilter.shouldBlock("https://www.youtube.com/pagead/interaction/"))
        assertTrue(YouTubeUrlFilter.shouldBlock("https://www.youtube.com/api/stats/ads?ad=1"))
        assertTrue(YouTubeUrlFilter.shouldBlock("https://www.youtube.com/ptracking?video_id=abc"))
        assertTrue(YouTubeUrlFilter.shouldBlock("https://www.youtube.com/get_midroll_info?ad=1"))
    }

    @Test
    fun `never blocks googlevideo playback`() {
        assertFalse(YouTubeUrlFilter.shouldBlock("https://rr3---sn-abc.googlevideo.com/videoplayback?id=1"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://rr3---sn-abc.googlevideo.com/pagead/weird"))
        assertTrue(YouTubeUrlFilter.isPlaybackHost("rr3---sn-abc.googlevideo.com"))
    }

    @Test
    fun `allows core YouTube pages and player scripts`() {
        assertFalse(YouTubeUrlFilter.shouldBlock("https://m.youtube.com/"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://www.youtube.com/watch?v=abc123"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://www.youtube.com/s/player/1234/player_ias.vflset/en_US/base.js"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
    }

    @Test
    fun `consults the domain filter engine`() {
        val filter = engine(blocklist = listOf("tracker.example"))
        assertTrue(YouTubeUrlFilter.shouldBlock("https://cdn.tracker.example/collect", filter))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://m.youtube.com/", filter))
    }

    @Test
    fun `playback hosts are exempt from the domain filter engine`() {
        val filter = engine(blocklist = listOf("googlevideo.com"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://rr1.googlevideo.com/videoplayback", filter))
    }

    @Test
    fun `user allowlist still wins inside the engine`() {
        val filter = engine(
            blocklist = listOf("ads.example"),
            userAllowlist = listOf("safe.ads.example"),
        )
        assertTrue(YouTubeUrlFilter.shouldBlock("https://ads.example/x", filter))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://safe.ads.example/x", filter))
    }

    @Test
    fun `malformed relative and blank urls fail open`() {
        assertFalse(YouTubeUrlFilter.shouldBlock(""))
        assertFalse(YouTubeUrlFilter.shouldBlock("   "))
        assertFalse(YouTubeUrlFilter.shouldBlock("not a url"))
        assertFalse(YouTubeUrlFilter.shouldBlock("/relative/path/pagead/"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://"))
    }

    @Test
    fun `lookalike hosts are not blocked`() {
        assertFalse(YouTubeUrlFilter.shouldBlock("https://notdoubleclick.net/"))
        assertFalse(YouTubeUrlFilter.shouldBlock("https://doubleclick.net.evil.example/"))
    }

    @Test
    fun `host matching is case insensitive and tolerates trailing dots`() {
        assertTrue(YouTubeUrlFilter.shouldBlock("HTTPS://AD.DOUBLECLICK.NET./x"))
        assertTrue(YouTubeUrlFilter.isPlaybackHost("RR1.GOOGLEVIDEO.COM"))
    }
}
