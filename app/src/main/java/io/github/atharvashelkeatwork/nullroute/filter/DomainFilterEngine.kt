package io.github.atharvashelkeatwork.nullroute.filter

import java.io.File

/**
 * Pure-Kotlin domain filter with strict precedence:
 *
 * ImmutableSafeAllowlist > UserAllowlist > UserBlocklist > Blocklists.
 *
 * Matching is suffix-based on label boundaries, so `ad.example.com` also
 * matches `cdn.ad.example.com` but never `notad.example.com`.
 *
 * Rules stream directly into flat suffix indexes: [fromFiles] reads one
 * downloaded list at a time and never retains the raw list text in memory
 * alongside the index, which keeps peak heap low for 1M+ rule lists and lets
 * a cancelled reload abort between lines.
 */
class DomainFilterEngine private constructor(builder: Builder) {

    private val safeAllowlist: ImmutableSafeAllowlist = builder.safeAllowlist

    private val blocklistTrie: DomainSuffixTrie = builder.blocklist
    private val blocklistExceptionTrie: DomainSuffixTrie = builder.blocklistExceptions
    private val userBlocklistTrie: DomainSuffixTrie = builder.userBlocklist
    private val userBlocklistExceptionTrie: DomainSuffixTrie = builder.userBlocklistExceptions
    private val userAllowlistTrie: DomainSuffixTrie = builder.userAllowlist

    /** Number of rules skipped because they were not supported. */
    val ignoredRuleCount: Int = builder.ignored

    /** Number of active rules loaded into the tries (block + exception + user). */
    val ruleCount: Int = builder.rules

    constructor(ruleSet: FilterRuleSet) : this(Builder().apply {
        safeAllowlist = ruleSet.safeAllowlist
        repeat(ruleSet.blocklistRules, onBlocked = ::addBlocked, onException = ::addBlocklistException)
        repeat(ruleSet.userBlocklistRules, onBlocked = ::addUserBlocklist, onException = ::addUserBlocklistException)
        repeat(ruleSet.userAllowlistRules, onBlocked = ::addUserAllowlist, onException = ::addUserAllowlist)
    })

    fun evaluate(rawDomain: String): FilterDecision {
        val domain = DomainNormalizer.normalize(rawDomain)
            ?: return FilterDecision(blocked = false, reason = FilterDecision.Reason.NO_MATCH)

        // One right-to-left rolling-hash pass covers all six filter indexes.
        val chain = SuffixHashChain(domain)
        safeAllowlist.matchedRule(chain)?.let {
            return FilterDecision(false, FilterDecision.Reason.SAFE_ALLOWLIST, it)
        }
        userAllowlistTrie.match(chain)?.let {
            return FilterDecision(false, FilterDecision.Reason.USER_ALLOWLIST, it)
        }
        userBlocklistExceptionTrie.match(chain)?.let {
            return FilterDecision(false, FilterDecision.Reason.USER_ALLOWLIST, it)
        }
        userBlocklistTrie.match(chain)?.let {
            return FilterDecision(true, FilterDecision.Reason.USER_BLOCKLIST, it)
        }
        blocklistExceptionTrie.match(chain)?.let {
            return FilterDecision(false, FilterDecision.Reason.BLOCKLIST_EXCEPTION, it)
        }
        blocklistTrie.match(chain)?.let {
            return FilterDecision(true, FilterDecision.Reason.BLOCKLIST, it)
        }
        return FilterDecision(false, FilterDecision.Reason.NO_MATCH)
    }

    fun isBlocked(rawDomain: String): Boolean = evaluate(rawDomain).blocked

    companion object {

        /**
         * Streams every rule source directly into the index, reading downloaded
         * files one at a time so only a single line buffer is ever resident.
         * [isActive] is polled between lines so cancelled reloads stop promptly.
         */
        fun fromFiles(
            safeAllowlistText: String,
            bundledBlocklistText: String,
            downloadedFiles: List<File>,
            userRules: UserRuleSet = UserRuleSet.EMPTY,
            isActive: () -> Boolean = { true },
        ): DomainFilterEngine {
            val builder = Builder()
            if (!isActive()) error("Rule load cancelled")
            builder.safeAllowlist = ImmutableSafeAllowlist.fromText(safeAllowlistText)
            builder.feed(
                bundledBlocklistText.lineSequence(),
                isActive = isActive,
                onBlocked = builder::addBlocked,
            )
            for (file in downloadedFiles) {
                if (!isActive()) error("Rule load cancelled")
                if (!file.isFile) continue
                file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    builder.feed(lines, isActive, builder::addBlocked) {
                        builder.addBlocklistException(it)
                    }
                }
            }
            if (userRules.blocklistText.isNotBlank()) {
                builder.feed(
                    userRules.blocklistText.lineSequence(),
                    isActive = isActive,
                    onBlocked = builder::addUserBlocklist,
                )
            }
            if (userRules.allowlistText.isNotBlank()) {
                builder.feed(
                    userRules.allowlistText.lineSequence(),
                    isActive = isActive,
                    onBlocked = builder::addUserAllowlist,
                )
            }
            return DomainFilterEngine(builder)
        }

        private fun Builder.repeat(
            texts: List<String>,
            onBlocked: (String) -> Unit,
            onException: (String) -> Unit,
        ) {
            for (text in texts) {
                feed(text.lineSequence(), onBlocked = onBlocked, onException = onException)
            }
        }

        private fun Builder.feed(
            lines: Sequence<String>,
            isActive: () -> Boolean = { true },
            onBlocked: (String) -> Unit,
            onException: (String) -> Unit = {},
        ) {
            ignored += FilterRuleParser.parseInto(lines, onBlocked, onException, isActive)
        }
    }
}

/** Mutable accumulator used only while constructing a [DomainFilterEngine]. */
private class Builder {
    var safeAllowlist: ImmutableSafeAllowlist = ImmutableSafeAllowlist.EMPTY
    val blocklist = DomainSuffixTrie()
    val blocklistExceptions = DomainSuffixTrie()
    val userBlocklist = DomainSuffixTrie()
    val userBlocklistExceptions = DomainSuffixTrie()
    val userAllowlist = DomainSuffixTrie()
    var ignored = 0
    var rules = 0

    fun addBlocked(domain: String) {
        if (blocklist.add(domain)) rules++
    }

    fun addBlocklistException(domain: String) {
        if (blocklistExceptions.add(domain)) rules++
    }

    fun addUserBlocklist(domain: String) {
        if (userBlocklist.add(domain)) rules++
    }

    fun addUserBlocklistException(domain: String) {
        if (userBlocklistExceptions.add(domain)) rules++
    }

    fun addUserAllowlist(domain: String) {
        if (userAllowlist.add(domain)) rules++
    }
}
