package io.github.atharvashelkeatwork.nullroute.filter

/**
 * Pure-Kotlin domain filter with strict precedence:
 *
 * ImmutableSafeAllowlist > UserAllowlist > UserBlocklist > Blocklists.
 *
 * Matching is suffix-based on label boundaries, so `ad.example.com` also
 * matches `cdn.ad.example.com` but never `notad.example.com`.
 *
 * Rule text is streamed directly into the tries: with several hundred
 * thousand remote rules, keeping the intermediate string lists alive would
 * double the memory footprint for no benefit.
 */
class DomainFilterEngine(ruleSet: FilterRuleSet) {

    private val safeAllowlist: ImmutableSafeAllowlist = ruleSet.safeAllowlist

    private val blocklistTrie: DomainSuffixTrie
    private val blocklistExceptionTrie: DomainSuffixTrie
    private val userBlocklistTrie: DomainSuffixTrie
    private val userBlocklistExceptionTrie: DomainSuffixTrie
    private val userAllowlistTrie: DomainSuffixTrie

    /** Number of rules skipped because they were not supported. */
    val ignoredRuleCount: Int

    /** Number of active rules loaded into the tries (block + exception + user). */
    val ruleCount: Int

    init {
        val blocklist = build(ruleSet.blocklistRules)
        blocklistTrie = blocklist.blocked
        blocklistExceptionTrie = blocklist.exceptions

        val userBlocklist = build(ruleSet.userBlocklistRules)
        userBlocklistTrie = userBlocklist.blocked
        userBlocklistExceptionTrie = userBlocklist.exceptions

        // Both allowlist rule shapes mean the same thing for the user list.
        val userAllowlist = build(ruleSet.userAllowlistRules, exceptionsIntoBlocked = true)
        userAllowlistTrie = userAllowlist.blocked

        ignoredRuleCount = blocklist.ignored + userBlocklist.ignored + userAllowlist.ignored
        ruleCount = blocklist.rules + userBlocklist.rules + userAllowlist.rules
    }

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

    private class TrieBuild(
        val blocked: DomainSuffixTrie,
        val exceptions: DomainSuffixTrie,
        val ignored: Int,
        val rules: Int,
    )

    private companion object {
        fun build(
            texts: List<String>,
            exceptionsIntoBlocked: Boolean = false,
        ): TrieBuild {
            val blocked = DomainSuffixTrie()
            val exceptions = DomainSuffixTrie()
            var ignored = 0
            var rules = 0

            val addBlocked: (String) -> Unit = { domain ->
                if (blocked.add(domain)) rules++
            }
            val addException: (String) -> Unit = { domain ->
                if (exceptionsIntoBlocked) {
                    if (blocked.add(domain)) rules++
                } else if (exceptions.add(domain)) {
                    rules++
                }
            }

            for (text in texts) {
                ignored += FilterRuleParser.parseInto(
                    lines = text.lineSequence(),
                    onBlocked = addBlocked,
                    onException = addException,
                )
            }
            return TrieBuild(blocked, exceptions, ignored, rules)
        }
    }
}
