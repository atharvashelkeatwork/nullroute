package io.github.atharvashelkeatwork.nullroute.filter

/** A downloadable filter list the user can enable from the Lists tab. */
data class FilterListSource(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
    /** Why this list was selected for the catalog, shown in the Lists tab. */
    val rationale: String,
)

/** Built-in remote lists. URLs point at plain hosts/domain rule files. */
object FilterListCatalog {

    /**
     * HaGeZi Multi PRO: the broadest quality-curated ads/tracker list.
     * Enabled by default because the bundled asset list is only a fallback.
     */
    val HAGEZI = FilterListSource(
        id = "hagezi",
        name = "HaGeZi Multi PRO",
        description = "High-coverage ads, trackers and telemetry domains",
        // Upstream moved plain-domain lists from domains/ to wildcard/*-onlydomains.txt;
        // the old jsDelivr @latest/domains/pro.txt URL now returns HTTP 403/404.
        url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/pro-onlydomains.txt",
        rationale = "Default · HaGeZi's balanced tier and upstream's recommended starting " +
            "list: broad ads/trackers/telemetry with low breakage.",
    )

    /** OISD Big: very broad ads/tracker/phishing coverage. Enabled by default. */
    val OISD = FilterListSource(
        id = "oisd",
        name = "OISD Big",
        description = "Broad ads, trackers and phishing domains",
        url = "https://big.oisd.nl/domainswild2",
        rationale = "Default · very broad backup coverage incl. phishing; overlaps " +
            "HaGeZi heavily and mainly catches its gaps.",
    )

    val STEVEN_BLACK = FilterListSource(
        id = "stevenblack",
        name = "StevenBlack Unified",
        description = "Ads, trackers and malware hosts list",
        url = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
        rationale = "Optional · long-standing hosts list that mostly duplicates the " +
            "defaults — enabling it adds few new domains.",
    )

    val ADGUARD = FilterListSource(
        id = "adguard",
        name = "AdGuard DNS Filter",
        description = "AdGuard's curated ads and tracker rules",
        url = "https://adguardteam.github.io/HostlistsRegistry/assets/filter_1.txt",
        rationale = "Optional · AdGuard's own curation, exceptions honored here; " +
            "overlaps the defaults, useful mainly if you prefer its picks.",
    )

    val ALL: List<FilterListSource> = listOf(HAGEZI, OISD, STEVEN_BLACK, ADGUARD)

    /** Lists enabled on a fresh install. */
    val DEFAULT_ENABLED: Set<String> = setOf(HAGEZI.id, OISD.id)

    fun byId(id: String): FilterListSource? = ALL.firstOrNull { it.id == id }
}
