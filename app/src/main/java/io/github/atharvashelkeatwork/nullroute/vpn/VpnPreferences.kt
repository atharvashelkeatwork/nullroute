package io.github.atharvashelkeatwork.nullroute.vpn

import android.content.Context
import io.github.atharvashelkeatwork.nullroute.dns.BlockedResponseMode
import io.github.atharvashelkeatwork.nullroute.upstream.DohPreset

/**
 * Persistent VPN settings.
 *
 * Everything here is written by the service and read by the UI/tile/boot
 * receiver, so defaults are chosen to be safe: no auto-start, no paused state,
 * Cloudflare DoH and the zero-address blocked response.
 */
class VpnPreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var pausedByUser: Boolean
        get() = prefs.getBoolean(KEY_PAUSED_BY_USER, false)
        set(value) = prefs.edit().putBoolean(KEY_PAUSED_BY_USER, value).apply()

    var autoStartOnBoot: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_START, value).apply()

    /** Last known protection state, used by the Quick Settings tile. */
    var protectionRunning: Boolean
        get() = prefs.getBoolean(KEY_RUNNING, false)
        set(value) = prefs.edit().putBoolean(KEY_RUNNING, value).apply()

    var dohPreset: DohPreset
        get() = DohPreset.entries
            .firstOrNull { it.name == prefs.getString(KEY_DOH_PRESET, null) }
            ?: DohPreset.CLOUDFLARE
        set(value) = prefs.edit().putString(KEY_DOH_PRESET, value.name).apply()

    var blockedResponseMode: BlockedResponseMode
        get() = BlockedResponseMode.entries
            .firstOrNull { it.name == prefs.getString(KEY_BLOCKED_MODE, null) }
            ?: BlockedResponseMode.ZERO_ADDRESS
        set(value) = prefs.edit().putString(KEY_BLOCKED_MODE, value.name).apply()

    /** Apps excluded from the VPN (banking, UPI, work profiles, ...). */
    var bypassPackages: Set<String>
        get() = prefs.getStringSet(KEY_BYPASS_PACKAGES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_BYPASS_PACKAGES, value.toSet()).apply()

    /** Whether UPI/banking defaults were already seeded into [bypassPackages]. */
    var bypassDefaultsSeeded: Boolean
        get() = prefs.getBoolean(KEY_BYPASS_DEFAULTS_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_BYPASS_DEFAULTS_SEEDED, value).apply()

    // --- local split DNS ---------------------------------------------------

    /** Whether `*.home.arpa`-style local names bypass public upstreams. */
    var localSplitDnsEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCAL_SPLIT_DNS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCAL_SPLIT_DNS_ENABLED, value).apply()

    /** Local suffix intercepted by split DNS (default `home.arpa`). */
    var localDomainSuffix: String
        get() = prefs.getString(KEY_LOCAL_DOMAIN_SUFFIX, LocalSplitDnsConfig.DEFAULT_SUFFIX)
            ?: LocalSplitDnsConfig.DEFAULT_SUFFIX
        set(value) = prefs.edit()
            .putString(KEY_LOCAL_DOMAIN_SUFFIX, LocalSplitDnsConfig.normalizeSuffix(value))
            .apply()

    /** mDNS `.local` host or literal IPv4 that local names resolve to. */
    var localTargetHost: String
        get() = prefs.getString(KEY_LOCAL_TARGET_HOST, LocalSplitDnsConfig.DEFAULT_TARGET)
            ?: LocalSplitDnsConfig.DEFAULT_TARGET
        set(value) = prefs.edit().putString(KEY_LOCAL_TARGET_HOST, value.trim()).apply()

    /** Current split-DNS settings as one immutable snapshot. */
    fun localSplitConfig(): LocalSplitDnsConfig = LocalSplitDnsConfig(
        enabled = localSplitDnsEnabled,
        localDomainSuffix = localDomainSuffix,
        localTargetHost = localTargetHost,
    )

    /** The Chrome secure-DNS tip stays dismissed across launches. */
    var chromeSecureDnsTipDismissed: Boolean
        get() = prefs.getBoolean(KEY_CHROME_DNS_TIP_DISMISSED, false)
        set(value) = prefs.edit().putBoolean(KEY_CHROME_DNS_TIP_DISMISSED, value).apply()

    companion object {
        const val NAME = "nullroute_vpn"

        private const val KEY_PAUSED_BY_USER = "paused_by_user"
        private const val KEY_AUTO_START = "auto_start_on_boot"
        private const val KEY_RUNNING = "protection_running"
        private const val KEY_DOH_PRESET = "doh_preset"
        private const val KEY_BLOCKED_MODE = "blocked_response_mode"
        private const val KEY_BYPASS_PACKAGES = "bypass_packages"
        private const val KEY_BYPASS_DEFAULTS_SEEDED = "bypass_defaults_seeded"
        private const val KEY_CHROME_DNS_TIP_DISMISSED = "chrome_dns_tip_dismissed"
        private const val KEY_LOCAL_SPLIT_DNS_ENABLED = "local_split_dns_enabled"
        private const val KEY_LOCAL_DOMAIN_SUFFIX = "local_domain_suffix"
        private const val KEY_LOCAL_TARGET_HOST = "local_target_host"
    }
}
