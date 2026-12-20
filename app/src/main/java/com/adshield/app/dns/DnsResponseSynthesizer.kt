package com.adshield.app.dns

/** How a blocked query is answered. */
enum class BlockedResponseMode {
    /** A -> `0.0.0.0`, AAAA -> `::`; other types get an empty NOERROR answer. */
    ZERO_ADDRESS,

    /** Answer with NXDOMAIN and no records. */
    NXDOMAIN,
}

/**
 * Builds local DNS responses for blocked queries so the client gets an answer
 * instantly instead of waiting for an upstream timeout.
 */
object DnsResponseSynthesizer {

    const val DEFAULT_TTL_SECONDS = 60

    private const val QUESTION_NAME_OFFSET = 12
    private const val ANSWER_NAME_POINTER = 0xC000 or QUESTION_NAME_OFFSET

    fun synthesize(
        query: DnsQuery,
        mode: BlockedResponseMode = BlockedResponseMode.ZERO_ADDRESS,
        ttlSeconds: Int = DEFAULT_TTL_SECONDS,
    ): ByteArray {
        val question = query.question
        val answerData = when {
            mode == BlockedResponseMode.ZERO_ADDRESS && question.type == DnsType.A -> ByteArray(4)
            mode == BlockedResponseMode.ZERO_ADDRESS && question.type == DnsType.AAAA -> ByteArray(16)
            else -> null
        }
        val rcode = if (mode == BlockedResponseMode.NXDOMAIN) {
            DnsFlags.RCODE_NXDOMAIN
        } else {
            DnsFlags.RCODE_NOERROR
        }
        return buildResponse(query, rcode, answerData, ttlSeconds)
    }

    /**
     * Empty answer carrying [rcode] (SERVFAIL by default).
     *
     * Used when every upstream resolver failed: the client gets an immediate,
     * valid error instead of a silently dropped packet and a long timeout.
     */
    fun synthesizeError(
        query: DnsQuery,
        rcode: Int = DnsFlags.RCODE_SERVFAIL,
    ): ByteArray = buildResponse(query, rcode and DnsFlags.RCODE_MASK, answerData = null)

    private fun buildResponse(
        query: DnsQuery,
        rcode: Int,
        answerData: ByteArray?,
        ttlSeconds: Int = DEFAULT_TTL_SECONDS,
    ): ByteArray {
        val question = query.question
        val encodedName = encodeName(question.labels)
        val answerSize = if (answerData == null) 0 else 2 + 2 + 2 + 4 + 2 + answerData.size
        val response = ByteArray(DnsMessageParser.HEADER_SIZE + encodedName.size + 4 + answerSize)

        writeUShort(response, 0, query.transactionId)
        writeUShort(
            response,
            2,
            DnsFlags.QR or DnsFlags.AA or DnsFlags.RA or
                (query.flags and DnsFlags.RD) or rcode,
        )
        writeUShort(response, 4, 1) // QDCOUNT
        writeUShort(response, 6, if (answerData == null) 0 else 1) // ANCOUNT
        writeUShort(response, 8, 0) // NSCOUNT
        writeUShort(response, 10, 0) // ARCOUNT

        encodedName.copyInto(response, DnsMessageParser.HEADER_SIZE)
        var position = DnsMessageParser.HEADER_SIZE + encodedName.size
        writeUShort(response, position, question.type)
        position += 2
        writeUShort(response, position, question.dnsClass)
        position += 2

        if (answerData != null) {
            writeUShort(response, position, ANSWER_NAME_POINTER)
            position += 2
            writeUShort(response, position, question.type)
            position += 2
            writeUShort(response, position, DnsClass.IN)
            position += 2
            writeUInt(response, position, ttlSeconds.toLong() and 0xFFFFFFFFL)
            position += 4
            writeUShort(response, position, answerData.size)
            position += 2
            answerData.copyInto(response, position)
        }

        return response
    }

    /** Encodes labels in uncompressed DNS wire format, including the root terminator. */
    fun encodeName(labels: List<String>): ByteArray {
        val size = labels.sumOf { it.length + 1 } + 1
        val encoded = ByteArray(size)
        var position = 0
        for (label in labels) {
            require(label.length in 1..63) { "Invalid DNS label length: ${label.length}" }
            encoded[position++] = label.length.toByte()
            label.toByteArray(Charsets.ISO_8859_1).copyInto(encoded, position)
            position += label.length
        }
        encoded[position] = 0
        return encoded
    }

    private fun writeUShort(target: ByteArray, index: Int, value: Int) {
        target[index] = (value ushr 8).toByte()
        target[index + 1] = value.toByte()
    }

    private fun writeUInt(target: ByteArray, index: Int, value: Long) {
        target[index] = (value ushr 24).toByte()
        target[index + 1] = (value ushr 16).toByte()
        target[index + 2] = (value ushr 8).toByte()
        target[index + 3] = value.toByte()
    }
}
