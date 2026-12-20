package io.github.atharvashelkeatwork.nullroute.filter

import android.content.Context

/**
 * Builds the live rule set from bundled assets, enabled downloaded lists and
 * the user's allow/block decisions. Called on every VPN (re)start.
 */
class FilterRuleProvider(private val context: Context) {

    fun build(): FilterRuleSet {
        val safeAllowlist = readAsset("safe_allowlist.txt")
        val bundled = readAsset("default_blocklist.txt")
        val preferences = FilterListPreferences(context)
        val store = FilterListStore(FilterListManager.filterListDirectory(context))
        val downloaded = store.readAll(preferences.enabledIds)
        val userRules = UserRulesRepository(context).snapshot()
        return RuleSetAssembler.assemble(
            safeAllowlistText = safeAllowlist,
            bundledBlocklistText = bundled,
            downloadedBlocklists = downloaded,
            userRules = userRules,
        )
    }

    private fun readAsset(name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }
}
