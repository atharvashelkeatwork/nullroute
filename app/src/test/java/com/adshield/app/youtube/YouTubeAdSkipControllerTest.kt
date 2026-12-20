package com.adshield.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAdSkipControllerTest {

    private data class FakeNode(
        override val viewId: String? = null,
        override val text: String? = null,
        override val contentDescription: String? = null,
        override val clickable: Boolean = false,
    ) : YouTubeUiNode

    private val skipButton = FakeNode(
        viewId = "com.google.android.youtube:id/skip_ad_button",
        text = "Skip ad",
        clickable = true,
    )
    private val adBadge = FakeNode(
        viewId = "com.google.android.youtube:id/ad_badge",
        text = "Ad",
    )

    private fun controller() = YouTubeAdSkipController()

    @Test
    fun `clicks the skip button on first sight`() {
        val outcome = controller().onNodes(0, listOf(skipButton), autoSkip = true, autoMute = false)

        assertEquals(skipButton, outcome.skipNode)
        assertFalse(outcome.mute)
    }

    @Test
    fun `debounces repeated skip clicks for 750ms`() {
        val controller = controller()

        assertEquals(skipButton, controller.onNodes(1_000, listOf(skipButton), true, false).skipNode)
        assertNull(controller.onNodes(1_100, listOf(skipButton), true, false).skipNode)
        assertNull(controller.onNodes(1_749, listOf(skipButton), true, false).skipNode)
        assertEquals(skipButton, controller.onNodes(1_750, listOf(skipButton), true, false).skipNode)
    }

    @Test
    fun `prefers a clickable skip node over a text child`() {
        val textChild = FakeNode(viewId = "skip_ad_button_text", text = "Skip ad", clickable = false)
        val outcome = controller().onNodes(
            0,
            listOf(textChild, skipButton),
            autoSkip = true,
            autoMute = false,
        )

        assertEquals(skipButton, outcome.skipNode)
    }

    @Test
    fun `does not click skip when auto-skip is off`() {
        val outcome = controller().onNodes(0, listOf(skipButton), autoSkip = false, autoMute = false)

        assertNull(outcome.skipNode)
    }

    @Test
    fun `matches skip by id, text and content description`() {
        val byId = FakeNode(viewId = "skip_ad_button")
        val byText = FakeNode(text = "Skip ads")
        val byDescription = FakeNode(contentDescription = "Skip ad")
        val controller = controller()

        assertTrue(controller.onNodes(0, listOf(byId), true, false).skipNode != null)
        assertTrue(controller.onNodes(1_000, listOf(byText), true, false).skipNode != null)
        assertTrue(controller.onNodes(2_000, listOf(byDescription), true, false).skipNode != null)
    }

    @Test
    fun `ignores unrelated buttons`() {
        val subscribe = FakeNode(text = "Subscribe", clickable = true)
        assertNull(controller().onNodes(0, listOf(subscribe), true, false).skipNode)
    }

    @Test
    fun `mutes once while an ad is playing`() {
        val controller = controller()

        val first = controller.onNodes(0, listOf(adBadge), autoSkip = false, autoMute = true)
        assertTrue(first.mute)
        assertTrue(first.adPlaying)
        assertTrue(controller.isMuted)

        val second = controller.onNodes(100, listOf(adBadge), autoSkip = false, autoMute = true)
        assertFalse(second.mute)
        assertFalse(second.restoreVolume)
    }

    @Test
    fun `restores volume when the ad disappears`() {
        val controller = controller()
        controller.onNodes(0, listOf(adBadge), autoSkip = false, autoMute = true)

        val outcome = controller.onNodes(100, emptyList(), autoSkip = false, autoMute = true)
        assertTrue(outcome.restoreVolume)
        assertFalse(outcome.mute)
        assertFalse(controller.isMuted)
    }

    @Test
    fun `restores volume when auto-mute is turned off mid-ad`() {
        val controller = controller()
        controller.onNodes(0, listOf(adBadge), autoSkip = false, autoMute = true)

        val outcome = controller.onNodes(100, listOf(adBadge), autoSkip = false, autoMute = false)
        assertTrue(outcome.restoreVolume)
        assertFalse(controller.isMuted)
    }

    @Test
    fun `never mutes when auto-mute is off`() {
        val outcome = controller().onNodes(0, listOf(adBadge), autoSkip = false, autoMute = false)

        assertFalse(outcome.mute)
        assertTrue(outcome.adPlaying)
    }

    @Test
    fun `leaving YouTube restores the saved volume exactly once`() {
        val controller = controller()
        controller.onNodes(0, listOf(adBadge), autoSkip = false, autoMute = true)

        assertTrue(controller.onLeftYouTube().restoreVolume)
        assertFalse(controller.onLeftYouTube().restoreVolume)
    }

    @Test
    fun `leaving YouTube resets the skip debounce`() {
        val controller = controller()
        assertEquals(skipButton, controller.onNodes(0, listOf(skipButton), true, false).skipNode)
        assertNull(controller.onNodes(100, listOf(skipButton), true, false).skipNode)

        controller.onLeftYouTube()

        assertEquals(skipButton, controller.onNodes(200, listOf(skipButton), true, false).skipNode)
    }

    @Test
    fun `ad countdown labels count as ad playback`() {
        val countdown = FakeNode(text = "Ad · 0:15")
        val outcome = controller().onNodes(0, listOf(countdown), autoSkip = false, autoMute = true)

        assertTrue(outcome.adPlaying)
        assertTrue(outcome.mute)
    }

    @Test
    fun `bare video timestamp is not an ad`() {
        val timestamp = FakeNode(text = "0:15")
        val outcome = controller().onNodes(0, listOf(timestamp), autoSkip = false, autoMute = true)

        assertFalse(outcome.adPlaying)
        assertFalse(outcome.mute)
    }

    @Test
    fun `ad-scoped bare countdown is an ad`() {
        val countdown = FakeNode(viewId = "ad_remaining_time", text = "0:15")
        assertTrue(controller().onNodes(0, listOf(countdown), false, true).adPlaying)
    }

    @Test
    fun `sponsored feed card alone does not mute`() {
        val sponsored = FakeNode(text = "Sponsored")
        val outcome = controller().onNodes(0, listOf(sponsored), autoSkip = false, autoMute = true)

        assertFalse(outcome.adPlaying)
        assertFalse(outcome.mute)
    }

    @Test
    fun `sponsored label next to a skip button is an ad`() {
        val sponsored = FakeNode(text = "Sponsored")
        val outcome = controller().onNodes(
            0,
            listOf(sponsored, skipButton),
            autoSkip = false,
            autoMute = true,
        )

        assertTrue(outcome.adPlaying)
        assertTrue(outcome.mute)
    }

    @Test
    fun `normalizes fully qualified view ids`() {
        assertEquals(
            "skip_ad_button",
            YouTubeAdNodeMatcher.normalizeViewId("com.google.android.youtube:id/skip_ad_button"),
        )
        assertEquals("ad_badge", YouTubeAdNodeMatcher.normalizeViewId("ad_badge"))
        assertNull(YouTubeAdNodeMatcher.normalizeViewId(null))
        assertNull(YouTubeAdNodeMatcher.normalizeViewId("   "))
    }

    @Test
    fun `reset forgets muted state without emitting an action`() {
        val controller = controller()
        controller.onNodes(0, listOf(adBadge), autoSkip = false, autoMute = true)
        controller.reset()

        assertFalse(controller.isMuted)
        assertFalse(controller.onLeftYouTube().restoreVolume)
    }
}
