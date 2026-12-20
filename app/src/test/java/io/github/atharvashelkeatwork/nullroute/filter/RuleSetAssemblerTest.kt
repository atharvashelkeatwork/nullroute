package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleSetAssemblerTest {

    private val safeAllowlist = "connectivitycheck.gstatic.com\n"
    private val bundled = "0.0.0.0 bundled-ad.example.com\n"

    private fun engine(
        downloaded: List<String> = emptyList(),
        userRules: UserRuleSet = UserRuleSet.EMPTY,
    ) = DomainFilterEngine(
        RuleSetAssembler.assemble(
            safeAllowlistText = safeAllowlist,
            bundledBlocklistText = bundled,
            downloadedBlocklists = downloaded,
            userRules = userRules,
        ),
    )

    @Test
    fun `bundled and downloaded rules are both applied`() {
        val engine = engine(downloaded = listOf("||remote-ad.example.net^"))

        assertTrue(engine.isBlocked("bundled-ad.example.com"))
        assertTrue(engine.isBlocked("remote-ad.example.net"))
        assertFalse(engine.isBlocked("example.com"))
    }

    @Test
    fun `user allowlist overrides a downloaded blocklist`() {
        val engine = engine(
            downloaded = listOf("||ads.example.net^"),
            userRules = UserRuleSet.EMPTY.allow("ads.example.net"),
        )

        assertFalse(engine.isBlocked("ads.example.net"))
    }

    @Test
    fun `user blocklist blocks without a remote list`() {
        val engine = engine(userRules = UserRuleSet.EMPTY.block("tracker.example.org"))

        assertTrue(engine.isBlocked("tracker.example.org"))
        assertTrue(engine.isBlocked("cdn.tracker.example.org"))
    }

    @Test
    fun `safe allowlist stays immutable against user blocks`() {
        val engine = engine(
            userRules = UserRuleSet.EMPTY.block("connectivitycheck.gstatic.com"),
        )

        assertFalse(engine.isBlocked("connectivitycheck.gstatic.com"))
    }

    @Test
    fun `blank sources are dropped and empty sets still work`() {
        val ruleSet = RuleSetAssembler.assemble(
            safeAllowlistText = safeAllowlist,
            bundledBlocklistText = "",
            downloadedBlocklists = listOf("", "   "),
            userRules = UserRuleSet.EMPTY,
        )

        assertTrue(ruleSet.blocklistRules.isEmpty())
        assertTrue(ruleSet.userAllowlistRules.isEmpty())
        assertTrue(ruleSet.userBlocklistRules.isEmpty())
    }

    @Test
    fun `downloaded adguard exceptions are honored`() {
        val engine = engine(
            downloaded = listOf("||ads.example.net^\n@@||safe.ads.example.net^\n"),
        )

        assertTrue(engine.isBlocked("ads.example.net"))
        assertFalse(engine.isBlocked("safe.ads.example.net"))
        assertEquals(0, engine.ignoredRuleCount)
    }
}
