package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserRuleSetTest {

    @Test
    fun `allow adds a normalized domain`() {
        val rules = UserRuleSet.EMPTY.allow("Safe.Example.COM")

        assertEquals(setOf("safe.example.com"), rules.allowedDomains)
        assertTrue(rules.blockedDomains.isEmpty())
    }

    @Test
    fun `allow moves a blocked domain`() {
        val rules = UserRuleSet.EMPTY.block("example.com").allow("example.com")

        assertTrue(rules.blockedDomains.isEmpty())
        assertEquals(setOf("example.com"), rules.allowedDomains)
    }

    @Test
    fun `block moves an allowed domain`() {
        val rules = UserRuleSet.EMPTY.allow("example.com").block("example.com")

        assertTrue(rules.allowedDomains.isEmpty())
        assertEquals(setOf("example.com"), rules.blockedDomains)
    }

    @Test
    fun `clear removes the domain from both lists`() {
        val rules = UserRuleSet.EMPTY.allow("a.example.com").block("b.example.com")
            .clear("a.example.com")

        assertTrue(rules.allowedDomains.isEmpty())
        assertEquals(setOf("b.example.com"), rules.blockedDomains)
    }

    @Test
    fun `invalid domains are ignored`() {
        val rules = UserRuleSet.EMPTY.allow("not a domain").block("10.0.0.1").allow("*")

        assertEquals(UserRuleSet.EMPTY, rules)
    }

    @Test
    fun `ruleFor reports the active rule`() {
        val rules = UserRuleSet.EMPTY.allow("allowed.example.com").block("blocked.example.com")

        assertEquals(UserRule.ALLOWED, rules.ruleFor("allowed.example.com"))
        assertEquals(UserRule.BLOCKED, rules.ruleFor("blocked.example.com"))
        assertNull(rules.ruleFor("other.example.com"))
        assertNull(rules.ruleFor(""))
    }

    @Test
    fun `rule texts are sorted one domain per line`() {
        val rules = UserRuleSet.EMPTY
            .allow("z.example.com").allow("a.example.com")
            .block("m.example.com")

        assertEquals("a.example.com\nz.example.com", rules.allowlistText)
        assertEquals("m.example.com", rules.blocklistText)
    }

    @Test
    fun `fromTexts drops overlaps and keeps allowlist precedence`() {
        val rules = UserRuleSet.fromTexts(
            allowlistText = "safe.example.com",
            blocklistText = "safe.example.com\nads.example.com",
        )

        assertEquals(setOf("safe.example.com"), rules.allowedDomains)
        assertEquals(setOf("ads.example.com"), rules.blockedDomains)
    }

    @Test
    fun `fromTexts handles null texts`() {
        assertEquals(UserRuleSet.EMPTY, UserRuleSet.fromTexts(null, null))
    }
}
