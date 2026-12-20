package io.github.atharvashelkeatwork.nullroute.dns

/** DNS record types NullRoute understands when inspecting TUN queries. */
object DnsType {
    const val A = 1
    const val NS = 2
    const val CNAME = 5
    const val SOA = 6
    const val PTR = 12
    const val MX = 15
    const val TXT = 16
    const val AAAA = 28
    const val SRV = 33
    const val OPT = 41
    const val SVCB = 64
    const val HTTPS = 65

    fun label(type: Int): String = when (type) {
        A -> "A"
        NS -> "NS"
        CNAME -> "CNAME"
        SOA -> "SOA"
        PTR -> "PTR"
        MX -> "MX"
        TXT -> "TXT"
        AAAA -> "AAAA"
        SRV -> "SRV"
        OPT -> "OPT"
        SVCB -> "SVCB"
        HTTPS -> "HTTPS"
        else -> "TYPE$type"
    }
}

object DnsClass {
    const val IN = 1
}

/** Header flag bits and response codes from RFC 1035. */
object DnsFlags {
    const val QR = 0x8000
    const val OPCODE_MASK = 0x7800
    const val AA = 0x0400
    const val TC = 0x0200
    const val RD = 0x0100
    const val RA = 0x0080
    const val RCODE_MASK = 0x000F

    const val RCODE_NOERROR = 0
    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3
}

/**
 * One DNS question in wire order.
 *
 * Labels are kept separately so a name can be re-encoded byte-for-byte even
 * when a label contains an unusual octet (labels are length-prefixed, not
 * dot-separated, on the wire).
 */
data class DnsQuestion(
    val labels: List<String>,
    val type: Int,
    val dnsClass: Int = DnsClass.IN,
) {
    val name: String get() = labels.joinToString(".")

    companion object {
        fun of(name: String, type: Int, dnsClass: Int = DnsClass.IN): DnsQuestion =
            DnsQuestion(
                labels = name.split('.').filter { it.isNotEmpty() },
                type = type,
                dnsClass = dnsClass,
            )
    }
}

/** Minimal parsed view of a DNS query: header fields plus the first question. */
data class DnsQuery(
    val transactionId: Int,
    val flags: Int,
    val question: DnsQuestion,
) {
    val isResponse: Boolean get() = flags and DnsFlags.QR != 0
    val opcode: Int get() = (flags and DnsFlags.OPCODE_MASK) ushr 11
    val recursionDesired: Boolean get() = flags and DnsFlags.RD != 0
    val rcode: Int get() = flags and DnsFlags.RCODE_MASK
}
