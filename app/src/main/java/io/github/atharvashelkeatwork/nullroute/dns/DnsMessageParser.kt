package io.github.atharvashelkeatwork.nullroute.dns

/**
 * Pure-Kotlin DNS wire-format parser for queries arriving through the TUN.
 *
 * The parser is deliberately defensive: every offset is bounds-checked and
 * compression pointers are loop-protected, so a malformed or truncated packet
 * returns `null` instead of throwing or reading outside the buffer.
 */
object DnsMessageParser {

    const val HEADER_SIZE = 12

    private const val MAX_POINTER_JUMPS = 64
    private const val MAX_NAME_LENGTH = 253
    private const val MAX_LABEL_LENGTH = 63

    /**
     * Parses [data] between [offset] and `offset + length`.
     *
     * Returns `null` when the header is incomplete, there is no question, the
     * question name is malformed, or the question section is truncated.
     */
    fun parse(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): DnsQuery? {
        if (offset < 0 || length < HEADER_SIZE || offset > data.size - length) return null
        val limit = offset + length

        val transactionId = readUShort(data, offset) ?: return null
        val flags = readUShort(data, offset + 2) ?: return null
        val questionCount = readUShort(data, offset + 4) ?: return null
        if (questionCount < 1) return null

        val (labels, afterName) = readName(data, offset + HEADER_SIZE, limit) ?: return null
        if (afterName + 4 > limit) return null
        val type = readUShort(data, afterName) ?: return null
        val dnsClass = readUShort(data, afterName + 2) ?: return null

        return DnsQuery(
            transactionId = transactionId,
            flags = flags,
            question = DnsQuestion(labels = labels, type = type, dnsClass = dnsClass),
        )
    }

    /**
     * Decodes a possibly-compressed name.
     *
     * @return the labels and the position immediately after the name in the
     *   original stream, or `null` for an invalid name.
     */
    private fun readName(data: ByteArray, start: Int, limit: Int): Pair<List<String>, Int>? {
        val labels = ArrayList<String>(4)
        val visitedPointers = HashSet<Int>()
        var position = start
        var afterName = -1
        var jumps = 0
        var nameLength = 0

        while (true) {
            if (position < 0 || position >= limit) return null
            val length = data[position].toInt() and 0xFF
            when {
                length == 0 -> {
                    if (afterName < 0) afterName = position + 1
                    return labels to afterName
                }

                length and 0xC0 == 0xC0 -> {
                    if (position + 1 >= limit) return null
                    val target = ((length and 0x3F) shl 8) or (data[position + 1].toInt() and 0xFF)
                    if (afterName < 0) afterName = position + 2
                    if (target >= limit || !visitedPointers.add(target)) return null
                    if (++jumps > MAX_POINTER_JUMPS) return null
                    position = target
                }

                length and 0xC0 != 0 -> return null // reserved label type
                length > MAX_LABEL_LENGTH -> return null

                else -> {
                    val labelStart = position + 1
                    if (labelStart + length > limit) return null
                    nameLength += length + 1
                    if (nameLength > MAX_NAME_LENGTH) return null
                    labels += String(data, labelStart, length, Charsets.ISO_8859_1)
                    position = labelStart + length
                }
            }
        }
    }

    private fun readUShort(data: ByteArray, index: Int): Int? {
        if (index < 0 || index + 1 >= data.size) return null
        return ((data[index].toInt() and 0xFF) shl 8) or (data[index + 1].toInt() and 0xFF)
    }
}
