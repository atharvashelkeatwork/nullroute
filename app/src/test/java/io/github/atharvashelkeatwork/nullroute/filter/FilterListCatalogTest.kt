package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterListCatalogTest {

    @Test
    fun `high coverage lists are enabled by default`() {
        assertEquals(setOf("hagezi", "oisd"), FilterListCatalog.DEFAULT_ENABLED)
    }

    @Test
    fun `catalog points at the documented real list urls`() {
        assertEquals(
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/pro-onlydomains.txt",
            FilterListCatalog.HAGEZI.url,
        )
        assertEquals("https://big.oisd.nl/domainswild2", FilterListCatalog.OISD.url)
        assertEquals(
            "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
            FilterListCatalog.STEVEN_BLACK.url,
        )
        assertEquals(
            "https://adguardteam.github.io/HostlistsRegistry/assets/filter_1.txt",
            FilterListCatalog.ADGUARD.url,
        )
    }

    @Test
    fun `every list explains why it was selected`() {
        for (source in FilterListCatalog.ALL) {
            assertTrue("Missing selection rationale for ${source.id}", source.rationale.isNotBlank())
        }
    }

    @Test
    fun `every default list exists in the catalog`() {
        for (id in FilterListCatalog.DEFAULT_ENABLED) {
            assertTrue("Missing catalog entry for $id", FilterListCatalog.byId(id) != null)
        }
    }
}
