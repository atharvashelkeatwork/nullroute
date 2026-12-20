package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainFilterEngineTest {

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
    fun `blocks exact domain and subdomains on label boundaries`() {
        val engine = engine(blocklist = listOf("doubleclick.net"))

        assertTrue(engine.isBlocked("doubleclick.net"))
        assertTrue(engine.isBlocked("ads.g.doubleclick.net"))
        assertFalse(engine.isBlocked("notdoubleclick.net"))
        assertFalse(engine.isBlocked("doubleclick.net.evil.example"))
    }

    @Test
    fun `parses hosts format with ip and inline comment`() {
        val engine = engine(
            blocklist = listOf(
                "0.0.0.0 ad.example.com  # tracker",
                "127.0.0.1 tracker.example.org",
            ),
        )

        assertTrue(engine.isBlocked("ad.example.com"))
        assertTrue(engine.isBlocked("cdn.ad.example.com"))
        assertTrue(engine.isBlocked("tracker.example.org"))
        assertFalse(engine.isBlocked("example.com"))
    }

    @Test
    fun `parses adguard domain rules and exceptions`() {
        val engine = engine(
            blocklist = listOf(
                "||ads.example.net^",
                "@@||safe.example.net^",
            ),
        )

        assertTrue(engine.isBlocked("ads.example.net"))
        assertTrue(engine.isBlocked("cdn.ads.example.net"))
        assertFalse(engine.isBlocked("safe.example.net"))
        assertFalse(engine.isBlocked("cdn.safe.example.net"))
    }

    @Test
    fun `safe allowlist has highest precedence`() {
        val safe = ImmutableSafeAllowlist.fromText("bank.example\n")
        val engine = engine(
            blocklist = listOf("bank.example"),
            userBlocklist = listOf("bank.example"),
            safeAllowlist = safe,
        )

        assertFalse(engine.isBlocked("bank.example"))
        assertFalse(engine.isBlocked("api.bank.example"))
        assertEquals(FilterDecision.Reason.SAFE_ALLOWLIST, engine.evaluate("api.bank.example").reason)
    }

    @Test
    fun `user allowlist beats blocklist`() {
        val engine = engine(
            blocklist = listOf("example.com"),
            userAllowlist = listOf("safe.example.com"),
        )

        assertTrue(engine.isBlocked("ads.example.com"))
        assertFalse(engine.isBlocked("safe.example.com"))
        assertEquals(FilterDecision.Reason.USER_ALLOWLIST, engine.evaluate("safe.example.com").reason)
    }

    @Test
    fun `user blocklist beats blocklist exception and blocklist`() {
        val engine = engine(
            blocklist = listOf("example.com", "@@||tracker.example.com^"),
            userBlocklist = listOf("tracker.example.com"),
        )

        assertEquals(FilterDecision.Reason.USER_BLOCKLIST, engine.evaluate("tracker.example.com").reason)
        assertTrue(engine.isBlocked("tracker.example.com"))
    }

    @Test
    fun `user blocklist beats bundled blocklist`() {
        val engine = engine(
            blocklist = listOf("example.com"),
            userBlocklist = listOf("ads.example.com"),
        )

        assertTrue(engine.isBlocked("ads.example.com"))
        assertEquals(FilterDecision.Reason.USER_BLOCKLIST, engine.evaluate("ads.example.com").reason)
    }

    @Test
    fun `blocklist exception beats blocklist`() {
        val engine = engine(blocklist = listOf("example.com", "@@||cdn.example.com^"))

        assertTrue(engine.isBlocked("ads.example.com"))
        assertFalse(engine.isBlocked("cdn.example.com"))
        assertEquals(FilterDecision.Reason.BLOCKLIST_EXCEPTION, engine.evaluate("cdn.example.com").reason)
    }

    @Test
    fun `normalizes case and trailing dot`() {
        val engine = engine(blocklist = listOf("Ads.Example.COM."))

        assertTrue(engine.isBlocked("ADS.EXAMPLE.COM"))
        assertTrue(engine.isBlocked("cdn.ads.example.com."))
    }

    @Test
    fun `invalid or empty domains are allowed`() {
        val engine = engine(blocklist = listOf("example.com"))

        assertFalse(engine.isBlocked(""))
        assertFalse(engine.isBlocked("   "))
        assertFalse(engine.isBlocked("not a domain"))
        assertFalse(engine.isBlocked("single-label"))
        assertEquals(FilterDecision.Reason.NO_MATCH, engine.evaluate("").reason)
    }

    @Test
    fun `reports ignored unsupported rules`() {
        val engine = engine(blocklist = listOf("/ad[0-9]+/", "example.com##.ad", "||valid.example.com^"))

        assertEquals(2, engine.ignoredRuleCount)
        assertTrue(engine.isBlocked("valid.example.com"))
    }

    @Test
    fun `plain domain lists with wildcard prefixes are parsed`() {
        val engine = engine(
            blocklist = listOf(
                """
                # plain domain list
                ads.example.com
                *.tracker.example.net
                .telemetry.example.org
                """.trimIndent(),
            ),
        )

        assertTrue(engine.isBlocked("ads.example.com"))
        assertTrue(engine.isBlocked("cdn.tracker.example.net"))
        assertTrue(engine.isBlocked("telemetry.example.org"))
        assertEquals(3, engine.ruleCount)
    }
}
