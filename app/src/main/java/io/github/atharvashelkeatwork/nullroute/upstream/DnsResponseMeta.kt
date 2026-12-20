package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsFlags
import io.github.atharvashelkeatwork.nullroute.dns.DnsMessageParser
import io.github.atharvashelkeatwork.nullroute.dns.DnsType

/**
 * Minimal view of a DNS response needed for caching and health tracking.
 *
 * [minTtlSeconds] is the smallest TTL across all answer/authority/additional
 * records except OPT pseudo-records (whose TTL field is not a TTL). It is
 * `null` when the response carries no cacheable records.
 */
data class DnsResponseMeta(
    val rcode: Int,
    val minTtlSeconds: Long?,
) {
    companion object {
        /** @return parsed metadata, or `null` for a truncated/malformed message. */
        fun parse(data: ByteArray): DnsResponseMeta? {
            if (data.size < DnsMessageParser.HEADER_SIZE) return null
            val flags = readUShort(data, 2)
            val questionCount = readUShort(data, 4)
            val recordCount = readUShort(data, 6) + readUShort(data, 8) + readUShort(data, 10)

            var position = DnsMessageParser.HEADER_SIZE
            repeat(questionCount) {
                position = skipName(data, position) ?: return null
                if (position + 4 > data.size) return null
                position += 4
            }

            var minTtl: Long? = null
            repeat(recordCount) {
                position = skipName(data, position) ?: return null
                if (position + 10 > data.size) return null
                val type = readUShort(data, position)
                val ttl = readUInt(data, position + 4)
                val rdLength = readUShort(data, position + 8)
                position += 10 + rdLength
                if (position > data.size) return null
                if (type != DnsType.OPT) {
                    // RFC 2181: TTLs with the high bit set are treated as zero.
                    val normalized = if (ttl > MAX_POSITIVE_TTL) 0L else ttl
                    minTtl = minOf(minTtl ?: normalized, normalized)
                }
            }

            return DnsResponseMeta(
                rcode = flags and DnsFlags.RCODE_MASK,
                minTtlSeconds = minTtl,
            )
        }

        private const val MAX_POSITIVE_TTL = 0x7FFFFFFFL

        /** Skips a (possibly compressed) name without following pointers. */
        private fun skipName(data: ByteArray, start: Int): Int? {
            var position = start
            while (true) {
                if (position >= data.size) return null
                val length = data[position].toInt() and 0xFF
                when {
                    length == 0 -> return position + 1
                    length and 0xC0 == 0xC0 ->
                        return if (position + 1 < data.size) position + 2 else null

                    length and 0xC0 != 0 -> return null
                    else -> {
                        position += 1 + length
                        if (position > data.size) return null
                    }
                }
            }
        }

        private fun readUShort(data: ByteArray, index: Int): Int =
            ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)

        private fun readUInt(data: ByteArray, index: Int): Long =
            ((data[index].toLong() and 0xFF) shl 24) or
                ((data[index + 1].toLong() and 0xFF) shl 16) or
                ((data[index + 2].toLong() and 0xFF) shl 8) or
                (data[index + 3].toLong() and 0xFF)
    }
}

/** Validates that an upstream response actually belongs to the query we sent. */
object DnsResponseValidator {

    fun matches(query: ByteArray, response: ByteArray): Boolean {
        if (query.size < 2 || response.size < DnsMessageParser.HEADER_SIZE) return false
        if (query[0] != response[0] || query[1] != response[1]) return false
        val flags = ((response[2].toInt() and 0xFF) shl 8) or (response[3].toInt() and 0xFF)
        return flags and DnsFlags.QR != 0
    }
}
