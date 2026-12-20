package io.github.atharvashelkeatwork.nullroute.filter

/** A downloadable filter list the user can enable from the Lists tab. */
data class FilterListSource(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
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
        url = "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/pro.txt",
    )

    /** OISD Big: very broad ads/tracker/phishing coverage. Enabled by default. */
    val OISD = FilterListSource(
        id = "oisd",
        name = "OISD Big",
        description = "Broad ads, trackers and phishing domains",
        url = "https://big.oisd.nl/domainswild2",
    )

    val STEVEN_BLACK = FilterListSource(
        id = "stevenblack",
        name = "StevenBlack Unified",
        description = "Ads, trackers and malware hosts list",
        url = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
    )

    val ADGUARD = FilterListSource(
        id = "adguard",
        name = "AdGuard DNS Filter",
        description = "AdGuard's curated ads and tracker rules",
        url = "https://adguardteam.github.io/HostlistsRegistry/assets/filter_1.txt",
    )

    val ALL: List<FilterListSource> = listOf(HAGEZI, OISD, STEVEN_BLACK, ADGUARD)

    /** Lists enabled on a fresh install. */
    val DEFAULT_ENABLED: Set<String> = setOf(HAGEZI.id, OISD.id)

    fun byId(id: String): FilterListSource? = ALL.firstOrNull { it.id == id }
}
