package io.github.atharvashelkeatwork.nullroute.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Suffix matching for local split-DNS (`home.arpa` by default). */
class LocalSplitDnsConfigTest {

    private val config = LocalSplitDnsConfig(
        enabled = true,
        localDomainSuffix = "home.arpa",
        localTargetHost = "hp-homeserver.local",
    )

    @Test
    fun `exact suffix and subdomains match`() {
        assertTrue(config.matches("home.arpa"))
        assertTrue(config.matches("nas.home.arpa"))
        assertTrue(config.matches("deep.nas.home.arpa"))
    }

    @Test
    fun `lookalike names do not match`() {
        assertFalse(config.matches("evilhome.arpa"))
        assertFalse(config.matches("home.arpa.evil.com"))
        assertFalse(config.matches("home.arpa2"))
        assertFalse(config.matches("not-home.arpa"))
    }

    @Test
    fun `matching is case-insensitive and ignores a trailing dot`() {
        assertTrue(config.matches("NAS.Home.ARPA."))
        assertTrue(config.matches("HOME.ARPA"))
    }

    @Test
    fun `suffix is normalized from wildcard and dotted forms`() {
        val wildcard = config.copy(localDomainSuffix = "*.home.arpa")
        assertEquals("home.arpa", wildcard.normalizedSuffix)
        assertTrue(wildcard.matches("nas.home.arpa"))

        val dotted = config.copy(localDomainSuffix = ".home.arpa.")
        assertEquals("home.arpa", dotted.normalizedSuffix)
    }

    @Test
    fun `custom suffix replaces the default`() {
        val lan = config.copy(localDomainSuffix = "home.lan")
        assertTrue(lan.matches("nas.home.lan"))
        assertFalse(lan.matches("nas.home.arpa"))
    }

    @Test
    fun `target is normalized to a lowercase host without trailing dot`() {
        val c = config.copy(localTargetHost = "HP-HomeServer.local.")
        assertEquals("hp-homeserver.local", c.normalizedTarget)
    }
}
