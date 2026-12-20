package io.github.atharvashelkeatwork.nullroute.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class AppIconCacheTest {

    @Test
    fun `least recently used entry is evicted at capacity`() {
        val cache = AppIconCache<String>(maxEntries = 2)
        cache.put("a", "icon-a")
        cache.put("b", "icon-b")

        // Touch "a" so "b" becomes the least recently used entry.
        assertEquals("icon-a", cache.get("a"))
        cache.put("c", "icon-c")

        assertEquals("icon-a", cache.get("a"))
        assertEquals("icon-c", cache.get("c"))
        assertNull(cache.get("b"))
        assertEquals(2, cache.size())
    }

    @Test
    fun `replacing a key keeps the cache size stable`() {
        val cache = AppIconCache<String>(maxEntries = 2)
        cache.put("a", "first")
        cache.put("b", "second")
        cache.put("a", "first-updated")

        assertEquals(2, cache.size())
        assertEquals("first-updated", cache.get("a"))
        assertEquals("second", cache.get("b"))
    }

    @Test
    fun `clear empties the cache`() {
        val cache = AppIconCache<String>(maxEntries = 3)
        cache.put("a", "icon-a")
        cache.put("b", "icon-b")
        cache.clear()

        assertEquals(0, cache.size())
        assertNull(cache.get("a"))
    }

    @Test
    fun `capacity must be positive`() {
        try {
            AppIconCache<String>(maxEntries = 0)
            fail("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }
}
