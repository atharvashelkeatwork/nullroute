package io.github.atharvashelkeatwork.nullroute.filter

/** Result of evaluating one domain against the filter engine. */
data class FilterDecision(
    val blocked: Boolean,
    val reason: Reason,
    val matchedRule: String? = null,
) {
    enum class Reason {
        SAFE_ALLOWLIST,
        USER_ALLOWLIST,
        USER_BLOCKLIST,
        BLOCKLIST_EXCEPTION,
        BLOCKLIST,
        NO_MATCH,
    }
}

/** Immutable snapshot of every rule source consulted by [DomainFilterEngine]. */
data class FilterRuleSet(
    val safeAllowlist: ImmutableSafeAllowlist,
    val blocklistRules: List<String> = emptyList(),
    val userBlocklistRules: List<String> = emptyList(),
    val userAllowlistRules: List<String> = emptyList(),
)
