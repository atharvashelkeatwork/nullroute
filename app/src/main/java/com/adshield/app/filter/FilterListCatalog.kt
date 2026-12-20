package com.adshield.app.filter

/** A downloadable filter list the user can enable from the Lists tab. */
data class FilterListSource(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
)

/** Built-in remote lists. URLs point at plain hosts/domain rule files. */
object FilterListCatalog {

    val STEVEN_BLACK = FilterListSource(
        id = "stevenblack",
        name = "StevenBlack",
        description = "Ads, trackers and malware hosts list",
        url = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
    )

    val OISD = FilterListSource(
        id = "oisd",
        name = "OISD",
        description = "Broad ads, trackers and phishing domains",
        url = "https://big.oisd.nl/domainswild",
    )

    val HAGEZI = FilterListSource(
        id = "hagezi",
        name = "Hagezi Pro",
        description = "Comprehensive ads and tracker domains",
        url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/pro.txt",
    )

    val ALL: List<FilterListSource> = listOf(STEVEN_BLACK, OISD, HAGEZI)

    fun byId(id: String): FilterListSource? = ALL.firstOrNull { it.id == id }
}
