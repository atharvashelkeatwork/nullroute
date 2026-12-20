package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeAllowlistTest {

    private val safeAllowlist = ImmutableSafeAllowlist.fromText(TestAssets.read("safe_allowlist.txt"))

    @Test
    fun `bundled safe allowlist covers captive portal os and payment endpoints`() {
        assertTrue(safeAllowlist.contains("connectivitycheck.gstatic.com"))
        assertTrue(safeAllowlist.contains("clients3.google.com"))
        assertTrue(safeAllowlist.contains("accounts.google.com"))
        assertTrue(safeAllowlist.contains("npci.org.in"))
        assertTrue(safeAllowlist.contains("api.onlinesbi.sbi"))
        assertFalse(safeAllowlist.contains("doubleclick.net"))
    }

    @Test
    fun `safe allowlist entries cannot be mutated`() {
        val mutable = safeAllowlist.entries as MutableList<String>
        assertThrows(UnsupportedOperationException::class.java) {
            mutable.add("evil.example")
        }
        assertFalse(safeAllowlist.contains("evil.example"))
    }

    @Test
    fun `safe allowlist overrides bundled and user blocklists`() {
        val engine = DomainFilterEngine(
            FilterRuleSet(
                safeAllowlist = safeAllowlist,
                blocklistRules = listOf(TestAssets.read("default_blocklist.txt"), "gstatic.com"),
                userBlocklistRules = listOf("google.com"),
            ),
        )

        assertFalse(engine.isBlocked("connectivitycheck.gstatic.com"))
        assertTrue(engine.isBlocked("ads.gstatic.com"))
        // accounts.google.com is on the safe allowlist even though google.com is user-blocked.
        assertFalse(engine.isBlocked("accounts.google.com"))
    }

    @Test
    fun `safe allowlist matching is suffix based on labels`() {
        assertTrue(safeAllowlist.contains("sub.connectivitycheck.gstatic.com"))
        assertFalse(safeAllowlist.contains("notconnectivitycheck.gstatic.com"))
        assertEquals("connectivitycheck.gstatic.com", safeAllowlist.matchedRule("x.connectivitycheck.gstatic.com"))
    }
}
