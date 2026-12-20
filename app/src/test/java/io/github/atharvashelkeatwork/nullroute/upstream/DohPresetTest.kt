package io.github.atharvashelkeatwork.nullroute.upstream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DohPresetTest {

    @Test
    fun `presets expose the documented resolver IPs and DoH URLs`() {
        assertEquals("1.1.1.1", DohPreset.CLOUDFLARE.ipAddress)
        assertEquals("https://cloudflare-dns.com/dns-query", DohPreset.CLOUDFLARE.dohUrl)
        assertEquals("9.9.9.9", DohPreset.QUAD9.ipAddress)
        assertEquals("https://dns.quad9.net/dns-query", DohPreset.QUAD9.dohUrl)
        assertEquals("8.8.8.8", DohPreset.GOOGLE.ipAddress)
        assertEquals("https://dns.google/dns-query", DohPreset.GOOGLE.dohUrl)
    }

    @Test
    fun `secondary is always a different resolver`() {
        for (preset in DohPreset.entries) {
            assertNotEquals(preset, preset.secondary)
        }
    }

    @Test
    fun `lookup by IP and URL round-trips`() {
        for (preset in DohPreset.entries) {
            assertEquals(preset, DohPreset.fromIp(preset.ipAddress))
            assertEquals(preset, DohPreset.fromUrl(preset.dohUrl))
        }
        assertNull(DohPreset.fromIp("10.0.0.1"))
    }
}
