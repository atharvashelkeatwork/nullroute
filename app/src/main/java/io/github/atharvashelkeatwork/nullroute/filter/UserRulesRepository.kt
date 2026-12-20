package io.github.atharvashelkeatwork.nullroute.filter

import android.content.Context

/** Persists the user's allow/block decisions made from the query log. */
class UserRulesRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun snapshot(): UserRuleSet = UserRuleSet(
        allowedDomains = prefs.getStringSet(KEY_ALLOWED, null)?.toSet() ?: emptySet(),
        blockedDomains = prefs.getStringSet(KEY_BLOCKED, null)?.toSet() ?: emptySet(),
    )

    fun allow(domain: String): UserRuleSet = update { it.allow(domain) }

    fun block(domain: String): UserRuleSet = update { it.block(domain) }

    fun clear(domain: String): UserRuleSet = update { it.clear(domain) }

    private fun update(transform: (UserRuleSet) -> UserRuleSet): UserRuleSet {
        val updated = transform(snapshot())
        prefs.edit()
            .putStringSet(KEY_ALLOWED, updated.allowedDomains)
            .putStringSet(KEY_BLOCKED, updated.blockedDomains)
            .apply()
        return updated
    }

    companion object {
        const val NAME = "nullroute_user_rules"
        private const val KEY_ALLOWED = "allowed_domains"
        private const val KEY_BLOCKED = "blocked_domains"
    }
}
