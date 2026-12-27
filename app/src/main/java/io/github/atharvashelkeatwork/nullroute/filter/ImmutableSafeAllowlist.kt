package io.github.atharvashelkeatwork.nullroute.filter

import java.util.Collections

/**
 * Allowlist that can never be overridden by user rules or remote blocklists.
 *
 * The class exposes no mutators and returns an unmodifiable domain list, so a
 * caller cannot add, remove or clear entries at runtime. The only way to build
 * one is [fromLines], which is meant to be fed the bundled, version-controlled
 * `assets/safe_allowlist.txt`.
 */
class ImmutableSafeAllowlist private constructor(
    private val trie: DomainSuffixTrie,
    domains: List<String>,
) {

    private val domains: List<String> = Collections.unmodifiableList(domains.toList())

    val entries: List<String> get() = domains

    fun contains(domain: String): Boolean = trie.match(SuffixHashChain(domain)) != null

    /** Returns the allowlist entry that matched, or null. */
    fun matchedRule(domain: String): String? = trie.match(SuffixHashChain(domain))

    internal fun matchedRule(chain: SuffixHashChain): String? = trie.match(chain)

    companion object {
        val EMPTY: ImmutableSafeAllowlist = fromLines(emptySequence())

        fun fromLines(lines: Sequence<String>): ImmutableSafeAllowlist {
            val parsed = FilterRuleParser.parse(lines)
            // Only domain rules make sense here; `@@` lines are treated as
            // allowlist entries too rather than silently dropped.
            val domains = (parsed.blocked + parsed.exceptions).distinct().sorted()
            return ImmutableSafeAllowlist(DomainSuffixTrie.of(domains), domains)
        }

        fun fromText(text: String): ImmutableSafeAllowlist = fromLines(text.lineSequence())
    }
}
