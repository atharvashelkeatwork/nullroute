package com.adshield.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityServiceMatcherTest {

    private val packageName = "com.adshield.app"
    private val className = "com.adshield.app.youtube.YouTubeAdSkipAccessibilityService"

    @Test
    fun `matches a fully qualified service entry`() {
        assertTrue(
            AccessibilityServiceMatcher.matches(
                "$packageName/$className",
                packageName,
                className,
            ),
        )
    }

    @Test
    fun `matches the shorthand dot notation`() {
        assertTrue(
            AccessibilityServiceMatcher.matches(
                "$packageName/.youtube.YouTubeAdSkipAccessibilityService",
                packageName,
                className,
            ),
        )
    }

    @Test
    fun `finds the service among several enabled services`() {
        val enabled = "com.other/.Service:$packageName/.youtube.YouTubeAdSkipAccessibilityService"
        assertTrue(AccessibilityServiceMatcher.matches(enabled, packageName, className))
    }

    @Test
    fun `rejects other packages and services`() {
        assertFalse(
            AccessibilityServiceMatcher.matches(
                "com.other/.youtube.YouTubeAdSkipAccessibilityService",
                packageName,
                className,
            ),
        )
        assertFalse(
            AccessibilityServiceMatcher.matches(
                "$packageName/.OtherService",
                packageName,
                className,
            ),
        )
    }

    @Test
    fun `null or blank settings never match`() {
        assertFalse(AccessibilityServiceMatcher.matches(null, packageName, className))
        assertFalse(AccessibilityServiceMatcher.matches("", packageName, className))
        assertFalse(AccessibilityServiceMatcher.matches("   ", packageName, className))
    }

    @Test
    fun `normalize expands shorthand and rejects malformed entries`() {
        assertEquals(
            "$packageName/$packageName.foo.Bar",
            AccessibilityServiceMatcher.normalize("$packageName/.foo.Bar"),
        )
        assertEquals("$packageName/foo.Bar", AccessibilityServiceMatcher.normalize("$packageName/foo.Bar"))
        assertNull(AccessibilityServiceMatcher.normalize("no-slash"))
        assertNull(AccessibilityServiceMatcher.normalize("/.Service"))
        assertNull(AccessibilityServiceMatcher.normalize("package/"))
    }
}
