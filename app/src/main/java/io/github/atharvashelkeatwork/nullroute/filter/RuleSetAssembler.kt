package io.github.atharvashelkeatwork.nullroute.filter

/** Combines every rule source into the snapshot consumed by [DomainFilterEngine]. */
object RuleSetAssembler {

    fun assemble(
        safeAllowlistText: String,
        bundledBlocklistText: String,
        downloadedBlocklists: List<String> = emptyList(),
        userRules: UserRuleSet = UserRuleSet.EMPTY,
    ): FilterRuleSet = FilterRuleSet(
        safeAllowlist = ImmutableSafeAllowlist.fromText(safeAllowlistText),
        blocklistRules = (listOf(bundledBlocklistText) + downloadedBlocklists)
            .filter { it.isNotBlank() },
        userBlocklistRules = listOf(userRules.blocklistText).filter { it.isNotBlank() },
        userAllowlistRules = listOf(userRules.allowlistText).filter { it.isNotBlank() },
    )
}
