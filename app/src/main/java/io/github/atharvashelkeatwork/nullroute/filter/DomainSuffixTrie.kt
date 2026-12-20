package io.github.atharvashelkeatwork.nullroute.filter

/**
 * Label-reversed trie used for fast suffix matching.
 *
 * A rule `ad.example.com` matches `ad.example.com` and every subdomain
 * (`x.ad.example.com`) but never `notad.example.com` or
 * `ad.example.com.evil.net`.
 *
 * Child maps are allocated lazily: most nodes are leaves, and a HashMap per
 * leaf would dominate the memory used by large remote lists.
 */
internal class DomainSuffixTrie {

    private class Node {
        var children: HashMap<String, Node>? = null
        var rule: String? = null
    }

    private val root = Node()

    /** Adds a rule; returns true when it was not already present. */
    fun add(domain: String): Boolean {
        val labels = domain.split('.')
        var node = root
        for (index in labels.indices.reversed()) {
            val children = node.children
                ?: HashMap<String, Node>(4).also { node.children = it }
            node = children.getOrPut(labels[index]) { Node() }
        }
        if (node.rule != null) return false
        node.rule = domain
        return true
    }

    /** Returns the rule domain that matched, or null when nothing matched. */
    fun match(domain: String): String? {
        val labels = domain.split('.')
        var node = root
        for (index in labels.indices.reversed()) {
            node = node.children?.get(labels[index]) ?: return null
            node.rule?.let { return it }
        }
        return null
    }

    fun isEmpty(): Boolean = root.children.isNullOrEmpty()

    companion object {
        fun of(domains: Iterable<String>): DomainSuffixTrie {
            val trie = DomainSuffixTrie()
            domains.forEach { trie.add(it) }
            return trie
        }
    }
}
