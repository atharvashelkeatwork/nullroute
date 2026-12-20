package com.adshield.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeWebScriptsTest {

    @Test
    fun `javascript string escaping handles quotes newlines and backslashes`() {
        assertEquals("'plain'", "plain".asJavaScriptString())
        assertEquals("'it\\'s'", "it's".asJavaScriptString())
        assertEquals("'line\\nbreak'", "line\nbreak".asJavaScriptString())
        assertEquals("'back\\\\slash'", "back\\slash".asJavaScriptString())
    }

    @Test
    fun `css hides promoted youtube surfaces`() {
        assertTrue(YouTubeWebScripts.HIDE_ADS_CSS.contains("ytm-promoted-sparkles-web-renderer"))
        assertTrue(YouTubeWebScripts.HIDE_ADS_CSS.contains("ytm-companion-ad-renderer"))
        assertTrue(YouTubeWebScripts.HIDE_ADS_CSS.contains(".ytp-ad-overlay-container"))
    }

    @Test
    fun `observer script is guarded and reacts to mutations`() {
        assertTrue(YouTubeWebScripts.OBSERVER_JS.contains("MutationObserver"))
        assertTrue(YouTubeWebScripts.OBSERVER_JS.contains("__adshieldObserver"))
        assertTrue(YouTubeWebScripts.OBSERVER_JS.contains("skip ad"))
    }

    @Test
    fun `css injection embeds the stylesheet as an escaped literal`() {
        assertTrue(YouTubeWebScripts.CSS_INJECTION_JS.contains("adshield-style"))
        assertTrue(YouTubeWebScripts.CSS_INJECTION_JS.contains("ytm-promoted-sparkles-web-renderer"))
        assertTrue(!YouTubeWebScripts.CSS_INJECTION_JS.contains("\n\n"))
    }
}
