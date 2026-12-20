package io.github.atharvashelkeatwork.nullroute.filter

/** Which explicit user rule applies to a domain, if any. */
enum class UserRule { ALLOWED, BLOCKED }

/**
 * Domains the user explicitly allowed or blocked from the query log.
 *
 * A domain lives in at most one of the two sets: allowing a blocked domain
 * moves it, and vice versa. Normalisation happens on every mutation so invalid
 * input (IPs, wildcards, empty strings) is ignored instead of being persisted.
 */
data class UserRuleSet(
    val allowedDomains: Set<String> = emptySet(),
    val blockedDomains: Set<String> = emptySet(),
) {

    val allowlistText: String get() = allowedDomains.sorted().joinToString("\n")
    val blocklistText: String get() = blockedDomains.sorted().joinToString("\n")

    fun allow(rawDomain: String): UserRuleSet {
        val domain = DomainNormalizer.normalize(rawDomain) ?: return this
        return copy(
            allowedDomains = allowedDomains + domain,
            blockedDomains = blockedDomains - domain,
        )
    }

    fun block(rawDomain: String): UserRuleSet {
        val domain = DomainNormalizer.normalize(rawDomain) ?: return this
        return copy(
            blockedDomains = blockedDomains + domain,
            allowedDomains = allowedDomains - domain,
        )
    }

    fun clear(rawDomain: String): UserRuleSet {
        val domain = DomainNormalizer.normalize(rawDomain) ?: return this
        return copy(
            blockedDomains = blockedDomains - domain,
            allowedDomains = allowedDomains - domain,
        )
    }

    fun ruleFor(rawDomain: String): UserRule? {
        val domain = DomainNormalizer.normalize(rawDomain) ?: return null
        return when {
            domain in allowedDomains -> UserRule.ALLOWED
            domain in blockedDomains -> UserRule.BLOCKED
            else -> null
        }
    }

    companion object {
        val EMPTY = UserRuleSet()

        fun fromTexts(allowlistText: String?, blocklistText: String?): UserRuleSet {
            fun parse(text: String?): Set<String> =
                text.orEmpty().lineSequence()
                    .mapNotNull(DomainNormalizer::normalize)
                    .toSet()

            val allowed = parse(allowlistText)
            val blocked = parse(blocklistText) - allowed
            return UserRuleSet(allowedDomains = allowed, blockedDomains = blocked)
        }
    }
}
