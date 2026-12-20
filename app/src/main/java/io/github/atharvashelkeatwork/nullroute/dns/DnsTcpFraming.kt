package io.github.atharvashelkeatwork.nullroute.dns

/** DNS-over-TCP framing (RFC 1035 section 4.2.2). */
object DnsTcpFraming {

    const val LENGTH_PREFIX_SIZE = 2

    fun frame(message: ByteArray): ByteArray {
        require(message.size <= 0xFFFF) { "DNS message too large for TCP framing" }
        val framed = ByteArray(LENGTH_PREFIX_SIZE + message.size)
        framed[0] = (message.size ushr 8).toByte()
        framed[1] = message.size.toByte()
        message.copyInto(framed, LENGTH_PREFIX_SIZE)
        return framed
    }

    /** Length announced by the prefix, or null when the prefix is incomplete. */
    fun messageLength(payload: ByteArray, offset: Int = 0): Int? {
        if (offset < 0 || offset + LENGTH_PREFIX_SIZE > payload.size) return null
        return ((payload[offset].toInt() and 0xFF) shl 8) or
            (payload[offset + 1].toInt() and 0xFF)
    }

    /** Extracts one complete length-prefixed message, or null when incomplete. */
    fun extractMessage(payload: ByteArray, offset: Int = 0): ByteArray? {
        val length = messageLength(payload, offset) ?: return null
        if (length == 0 || offset + LENGTH_PREFIX_SIZE + length > payload.size) return null
        return payload.copyOfRange(offset + LENGTH_PREFIX_SIZE, offset + LENGTH_PREFIX_SIZE + length)
    }
}
