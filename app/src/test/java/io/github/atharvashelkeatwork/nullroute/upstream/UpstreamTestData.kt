package io.github.atharvashelkeatwork.nullroute.upstream

import io.github.atharvashelkeatwork.nullroute.dns.DnsClass
import io.github.atharvashelkeatwork.nullroute.dns.DnsType

/**
 * Hand-encoded DNS queries/responses for the M3 tests.
 *
 * Built directly from the RFC 1035 layouts so production code is never used
 * to generate its own test input.
 */
internal object UpstreamTestData {

    fun name(name: String): ByteArray {
        val labels = name.split('.').filter { it.isNotEmpty() }
        val out = ByteArray(labels.sumOf { it.length + 1 } + 1)
        var position = 0
        for (label in labels) {
            out[position++] = label.length.toByte()
            label.toByteArray(Charsets.US_ASCII).copyInto(out, position)
            position += label.length
        }
        out[position] = 0
        return out
    }

    fun query(
        transactionId: Int = 0x1234,
        name: String = "ads.example.com",
        type: Int = DnsType.A,
        dnsClass: Int = DnsClass.IN,
    ): ByteArray = concat(
        header(transactionId = transactionId, flags = 0x0100, questionCount = 1),
        name(name),
        uShort(type),
        uShort(dnsClass),
    )

    fun header(
        transactionId: Int,
        flags: Int,
        questionCount: Int = 0,
        answerCount: Int = 0,
        authorityCount: Int = 0,
        additionalCount: Int = 0,
    ): ByteArray {
        val out = ByteArray(12)
        writeUShort(out, 0, transactionId)
        writeUShort(out, 2, flags)
        writeUShort(out, 4, questionCount)
        writeUShort(out, 6, answerCount)
        writeUShort(out, 8, authorityCount)
        writeUShort(out, 10, additionalCount)
        return out
    }

    data class Record(
        val type: Int,
        val ttl: Long,
        val rdata: ByteArray = ByteArray(0),
        val name: ByteArray = byteArrayOf(0xC0.toByte(), 0x0C),
        val dnsClass: Int = DnsClass.IN,
    )

    fun response(
        query: ByteArray,
        answers: List<Record> = listOf(aRecord()),
        authorities: List<Record> = emptyList(),
        additional: List<Record> = emptyList(),
        rcode: Int = 0,
        transactionId: Int? = null,
        flags: Int = 0x8180,
    ): ByteArray {
        val id = transactionId ?: readUShort(query, 0)
        val question = query.copyOfRange(12, query.size)
        val records = (answers + authorities + additional).map { encodeRecord(it) }
        return concat(
            header(
                transactionId = id,
                flags = flags or rcode,
                questionCount = 1,
                answerCount = answers.size,
                authorityCount = authorities.size,
                additionalCount = additional.size,
            ),
            question,
            *records.toTypedArray(),
        )
    }

    fun aRecord(ip: String = "93.184.216.34", ttl: Long = 300): Record =
        Record(
            type = DnsType.A,
            ttl = ttl,
            rdata = ip.split('.').map { it.toInt().toByte() }.toByteArray(),
        )

    fun optRecord(ttl: Long = 86_400): Record =
        Record(type = DnsType.OPT, ttl = ttl, name = byteArrayOf(0))

    private fun encodeRecord(record: Record): ByteArray = concat(
        record.name,
        uShort(record.type),
        uShort(record.dnsClass),
        uInt(record.ttl),
        uShort(record.rdata.size),
        record.rdata,
    )

    fun uShort(value: Int): ByteArray =
        byteArrayOf((value ushr 8).toByte(), value.toByte())

    fun uInt(value: Long): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    fun readUShort(data: ByteArray, index: Int): Int =
        ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)

    fun writeUShort(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 8).toByte()
        target[index + 1] = value.toByte()
    }

    fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArray(parts.sumOf { it.size })
        var offset = 0
        for (part in parts) {
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }
}
