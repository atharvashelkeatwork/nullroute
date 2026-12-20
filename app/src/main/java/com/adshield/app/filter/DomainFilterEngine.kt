package com.adshield.app.filter

/**
 * Pure-Kotlin domain filter with strict precedence:
 *
 * ImmutableSafeAllowlist > UserAllowlist > UserBlocklist > Blocklists.
 *
 * Matching is suffix-based on label boundaries, so `ad.example.com` also
 * matches `cdn.ad.example.com` but never `notad.example.com`.
 */
class DomainFilterEngine(ruleSet: FilterRuleSet) {

    private val safeAllowlist: ImmutableSafeAllowlist = ruleSet.safeAllowlist

    private val blocklist = parseRuleTexts(ruleSet.blocklistRules)
    private val userBlocklist = parseRuleTexts(ruleSet.userBlocklistRules)
    private val userAllowlist = parseRuleTexts(ruleSet.userAllowlistRules)

    private val blocklistTrie = DomainSuffixTrie.of(blocklist.blocked)
    private val blocklistExceptionTrie = DomainSuffixTrie.of(blocklist.exceptions)

    private val userBlocklistTrie = DomainSuffixTrie.of(userBlocklist.blocked)
    private val userBlocklistExceptionTrie = DomainSuffixTrie.of(userBlocklist.exceptions)

    private val userAllowlistTrie = DomainSuffixTrie.of(userAllowlist.blocked + userAllowlist.exceptions)

    /** Number of rules skipped because they were not supported. */
    val ignoredRuleCount: Int =
        blocklist.ignored + userBlocklist.ignored + userAllowlist.ignored

    fun evaluate(rawDomain: String): FilterDecision {
        val domain = DomainNormalizer.normalize(rawDomain)
            ?: return FilterDecision(blocked = false, reason = FilterDecision.Reason.NO_MATCH)

        safeAllowlist.matchedRule(domain)?.let {
            return FilterDecision(false, FilterDecision.Reason.SAFE_ALLOWLIST, it)
        }
        userAllowlistTrie.match(domain)?.let {
            return FilterDecision(false, FilterDecision.Reason.USER_ALLOWLIST, it)
        }
        userBlocklistExceptionTrie.match(domain)?.let {
            return FilterDecision(false, FilterDecision.Reason.USER_ALLOWLIST, it)
        }
        userBlocklistTrie.match(domain)?.let {
            return FilterDecision(true, FilterDecision.Reason.USER_BLOCKLIST, it)
        }
        blocklistExceptionTrie.match(domain)?.let {
            return FilterDecision(false, FilterDecision.Reason.BLOCKLIST_EXCEPTION, it)
        }
        blocklistTrie.match(domain)?.let {
            return FilterDecision(true, FilterDecision.Reason.BLOCKLIST, it)
        }
        return FilterDecision(false, FilterDecision.Reason.NO_MATCH)
    }

    fun isBlocked(rawDomain: String): Boolean = evaluate(rawDomain).blocked

    private companion object {
        /** Rule sources are text blobs; each may contain many lines. */
        fun parseRuleTexts(texts: List<String>): FilterRuleParser.ParsedRules =
            FilterRuleParser.parse(texts.asSequence().flatMap { it.lineSequence() })
    }
}
