package io.github.atharvashelkeatwork.nullroute.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultBypassPackagesTest {

    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val phonePe = "com.phonepe.app"
    private val hdfc = "com.hdfcbank.android.now"

    @Test
    fun `covers the expected UPI and banking apps`() {
        val packages = DefaultBypassPackages.PACKAGES
        for (expected in listOf(
            gpay,
            phonePe,
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.dreamplug.androidapp",
            hdfc,
            "org.npci.token.hdfc",
            "com.csam.icici.bank.imobile",
            "com.sbi.lotusintouch",
            "com.axis.mobile",
        )) {
            assertTrue("missing $expected", expected in packages)
        }
        assertEquals(packages.size, packages.distinct().size)
    }

    @Test
    fun `seeds only installed defaults`() {
        val additions = DefaultBypassPackages.seedAdditions(
            existing = emptySet(),
            installed = setOf(gpay, phonePe, "com.example.not.a.default"),
        )

        assertEquals(setOf(gpay, phonePe), additions)
    }

    @Test
    fun `keeps existing bypasses and never duplicates them`() {
        val additions = DefaultBypassPackages.seedAdditions(
            existing = setOf(gpay, "com.example.chat"),
            installed = setOf(gpay, hdfc),
        )

        assertEquals(setOf(hdfc), additions)
    }

    @Test
    fun `returns an empty set when every default is already handled`() {
        assertTrue(
            DefaultBypassPackages.seedAdditions(
                existing = emptySet(),
                installed = emptySet(),
            ).isEmpty(),
        )
        assertTrue(
            DefaultBypassPackages.seedAdditions(
                existing = DefaultBypassPackages.PACKAGES.toSet(),
                installed = DefaultBypassPackages.PACKAGES.toSet(),
            ).isEmpty(),
        )
    }
}
