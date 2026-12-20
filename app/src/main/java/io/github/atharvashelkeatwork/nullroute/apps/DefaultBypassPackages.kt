package io.github.atharvashelkeatwork.nullroute.apps

/**
 * UPI and banking apps excluded from the VPN by default.
 *
 * Payments can hard-fail when they are routed through a local VPN, so these
 * are pre-added to the per-app bypass list on first launch. The Apps tab still
 * lets the user toggle every entry.
 */
object DefaultBypassPackages {

    val PACKAGES: List<String> = listOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app", // PhonePe
        "net.one97.paytm", // Paytm
        "in.org.npci.upiapp", // BHIM
        "com.dreamplug.androidapp", // CRED
        "com.hdfcbank.android.now", // HDFC Bank
        "org.npci.token.hdfc", // HDFC Digital Rupee
        "com.csam.icici.bank.imobile", // iMobile Pay
        "com.sbi.lotusintouch", // YONO SBI
        "com.axis.mobile", // Axis Mobile
    )

    /**
     * Bypass entries to add on first launch: defaults that are installed and
     * not already bypassed. Empty when there is nothing to add.
     */
    fun seedAdditions(existing: Set<String>, installed: Set<String>): Set<String> =
        PACKAGES.filterTo(LinkedHashSet()) { it in installed && it !in existing }
}
