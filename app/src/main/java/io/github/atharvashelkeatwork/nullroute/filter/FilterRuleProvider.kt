package io.github.atharvashelkeatwork.nullroute.filter

import android.content.Context

/**
 * Builds the live rule set from bundled assets, enabled downloaded lists and
 * the user's allow/block decisions.
 *
 * [buildFast] reads only the tiny bundled assets (~1 KB) plus the user's rules
 * so the VPN tunnel can be established immediately. [buildEngine] streams the
 * downloaded list files one by one into a [DomainFilterEngine] off the
 * activation critical path, then the engine is swapped in without tearing down
 * the tunnel.
 */
class FilterRuleProvider(private val context: Context) {

    /** Low-latency rule set used to bring the TUN up without a multi-second parse. */
    fun buildFast(): FilterRuleSet = assemble(downloadedBlocklists = emptyList())

    /** Complete rule set including every enabled downloaded list. */
    fun build(): FilterRuleSet {
        val preferences = FilterListPreferences(context)
        val store = FilterListStore(FilterListManager.filterListDirectory(context))
        return assemble(downloadedBlocklists = store.readAll(preferences.enabledIds))
    }

    /**
     * Streams all enabled downloaded lists directly into the engine without
     * holding their raw text in memory alongside the suffix indexes.
     */
    fun buildEngine(isActive: () -> Boolean = { true }): DomainFilterEngine {
        val preferences = FilterListPreferences(context)
        val store = FilterListStore(FilterListManager.filterListDirectory(context))
        val files = preferences.enabledIds
            .sorted()
            .map(store::activeFile)
        return DomainFilterEngine.fromFiles(
            safeAllowlistText = readAsset("safe_allowlist.txt"),
            bundledBlocklistText = readAsset("default_blocklist.txt"),
            downloadedFiles = files,
            userRules = UserRulesRepository(context).snapshot(),
            isActive = isActive,
        )
    }

    private fun assemble(downloadedBlocklists: List<String>): FilterRuleSet =
        RuleSetAssembler.assemble(
            safeAllowlistText = readAsset("safe_allowlist.txt"),
            bundledBlocklistText = readAsset("default_blocklist.txt"),
            downloadedBlocklists = downloadedBlocklists,
            userRules = UserRulesRepository(context).snapshot(),
        )

    private fun readAsset(name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }
}
