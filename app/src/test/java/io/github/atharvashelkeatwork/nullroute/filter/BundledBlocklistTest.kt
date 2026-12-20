package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledBlocklistTest {

    private val engine = DomainFilterEngine(
        FilterRuleSet(
            safeAllowlist = ImmutableSafeAllowlist.EMPTY,
            blocklistRules = listOf(TestAssets.read("default_blocklist.txt")),
        ),
    )

    @Test
    fun `bundled blocklist parses without ignored rules`() {
        assertEquals(0, engine.ignoredRuleCount)
    }

    @Test
    fun `bundled blocklist blocks known ad and tracker domains`() {
        assertTrue(engine.isBlocked("doubleclick.net"))
        assertTrue(engine.isBlocked("pagead2.googlesyndication.com"))
        assertTrue(engine.isBlocked("pixel.advertising.com"))
        assertTrue(engine.isBlocked("ads.tapjoy.com"))
    }

    @Test
    fun `bundled blocklist does not block core video domains`() {
        assertFalse(engine.isBlocked("googlevideo.com"))
        assertFalse(engine.isBlocked("vimeo.com"))
        assertFalse(engine.isBlocked("dailymotion.com"))
    }
}
