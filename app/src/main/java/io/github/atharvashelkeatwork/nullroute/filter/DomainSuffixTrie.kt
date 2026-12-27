package io.github.atharvashelkeatwork.nullroute.filter

/**
 * Label-reversed suffix index backed by a flat open-addressed hash table.
 *
 * A rule `ad.example.com` matches `ad.example.com` and every subdomain
 * (`x.ad.example.com`) but never `notad.example.com` or
 * `ad.example.com.evil.net`.
 *
 * Instead of allocating a `Node` plus a `HashMap` at every internal trie node
 * (hundreds of thousands of objects for large filter lists), every rule is
 * stored once in a flat `String[]` and indexed by the 32-bit hash of its full
 * suffix. Lookups walk the dot boundaries from right to left using an
 * O(length) incremental rolling hash with **zero string/array allocations**.
 */
internal class DomainSuffixTrie(initialCapacity: Int = 16) {

    private var slots: IntArray = IntArray(tableSize(initialCapacity))
    private var keys: Array<String?> = arrayOfNulls(initialCapacity.coerceAtLeast(4))
    private var hashes: IntArray = IntArray(keys.size)
    private var size = 0
    private var resizeThreshold = (slots.size * LOAD_FACTOR).toInt().coerceAtLeast(1)

    /** Adds a rule; returns true when it was not already present. */
    fun add(domain: String): Boolean {
        val hash = hashOf(domain, 0, domain.length)
        if (find(domain, 0, domain.length, hash) >= 0) return false
        if (size >= resizeThreshold) rehash()
        var slot = hash and (slots.size - 1)
        while (slots[slot] != 0) slot = (slot + 1) and (slots.size - 1)
        if (size == keys.size) growKeys()
        keys[size] = domain
        hashes[size] = hash
        slots[slot] = size + 1
        size++
        return true
    }

    /** Returns the rule domain that matched, or null when nothing matched. */
    fun match(domain: String): String? = match(SuffixHashChain(domain))

    /** Matches using suffix hashes computed once for all filter tries. */
    fun match(chain: SuffixHashChain): String? {
        val domain = chain.domain
        val len = domain.length
        for (i in 0 until chain.count) {
            val idx = find(domain, chain.starts[i], len, chain.hashes[i])
            if (idx >= 0) return keys[idx]
        }
        return null
    }

    fun isEmpty(): Boolean = size == 0

    private fun find(text: String, start: Int, end: Int, hash: Int): Int {
        var slot = hash and (slots.size - 1)
        while (true) {
            val entry = slots[slot]
            if (entry == 0) return -1
            val idx = entry - 1
            if (hashes[idx] == hash) {
                val key = keys[idx]!!
                if (key.length == end - start &&
                    key.regionMatches(0, text, start, end - start)
                ) return idx
            }
            slot = (slot + 1) and (slots.size - 1)
        }
    }

    private fun rehash() {
        val newSlots = IntArray(slots.size * 2)
        val mask = newSlots.size - 1
        for (i in 0 until size) {
            var slot = hashes[i] and mask
            while (newSlots[slot] != 0) slot = (slot + 1) and mask
            newSlots[slot] = i + 1
        }
        slots = newSlots
        resizeThreshold = (slots.size * LOAD_FACTOR).toInt().coerceAtLeast(1)
    }

    private fun growKeys() {
        val newCapacity = keys.size * 2
        keys = keys.copyOf(newCapacity)
        hashes = hashes.copyOf(newCapacity)
    }

    companion object {
        private const val LOAD_FACTOR = 0.65f
        private const val BASE = 31

        private val POWERS = IntArray(256).also {
            it[0] = 1
            for (i in 1 until it.size) it[i] = it[i - 1] * BASE
        }

        private fun tableSize(expected: Int): Int {
            var size = 16
            while (size < expected / LOAD_FACTOR) size = size shl 1
            return size
        }

        internal fun hashOf(text: String, start: Int, end: Int): Int {
            var h = 0
            for (i in start until end) h = h * BASE + text[i].code
            return h
        }

        internal fun power(length: Int): Int =
            if (length < POWERS.size) POWERS[length] else POWERS[255]

        fun of(domains: Iterable<String>): DomainSuffixTrie {
            val trie = DomainSuffixTrie(domains.collectionSizeOrDefault(1024))
            domains.forEach { trie.add(it) }
            return trie
        }

        private fun Iterable<String>.collectionSizeOrDefault(default: Int): Int =
            if (this is Collection<*>) size else default
    }
}

/**
 * Precomputed hashes for every suffix of a domain, ordered from the most
 * specific suffix (full domain) down to the TLD. Computed in a single
 * right-to-left pass so all six filter tries can be queried without rehashing.
 */
internal class SuffixHashChain(val domain: String) {
    val starts = IntArray(MAX_LABELS)
    val hashes = IntArray(MAX_LABELS)
    var count = 0

    init {
        val len = domain.length
        var suffixHash = 0
        var suffixLen = 0
        var end = len
        while (end > 0 && count < MAX_LABELS) {
            val dot = domain.lastIndexOf('.', end - 1)
            val start = if (dot < 0) 0 else dot + 1
            // Include the dot separator between this label and the suffix so
            // the rolling hash stays over contiguous substrings of the domain.
            val segmentEnd = if (end < len) end + 1 else end
            val segmentHash = DomainSuffixTrie.hashOf(domain, start, segmentEnd)
            suffixHash = segmentHash * DomainSuffixTrie.power(suffixLen) + suffixHash
            suffixLen = len - start
            starts[count] = start
            hashes[count] = suffixHash
            count++
            if (dot < 0) break
            end = dot
        }
    }

    private companion object {
        const val MAX_LABELS = 128
    }
}
