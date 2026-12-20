package com.adshield.app.filter

/**
 * Label-reversed trie used for fast suffix matching.
 *
 * A rule `ad.example.com` matches `ad.example.com` and every subdomain
 * (`x.ad.example.com`) but never `notad.example.com` or
 * `ad.example.com.evil.net`.
 */
internal class DomainSuffixTrie {

    private class Node {
        val children = HashMap<String, Node>(4)
        var rule: String? = null
    }

    private val root = Node()

    fun add(domain: String) {
        val labels = domain.split('.')
        var node = root
        for (index in labels.indices.reversed()) {
            node = node.children.getOrPut(labels[index]) { Node() }
        }
        if (node.rule == null) node.rule = domain
    }

    /** Returns the rule domain that matched, or null when nothing matched. */
    fun match(domain: String): String? {
        val labels = domain.split('.')
        var node = root
        for (index in labels.indices.reversed()) {
            node = node.children[labels[index]] ?: return null
            node.rule?.let { return it }
        }
        return null
    }

    fun isEmpty(): Boolean = root.children.isEmpty()

    companion object {
        fun of(domains: Iterable<String>): DomainSuffixTrie {
            val trie = DomainSuffixTrie()
            domains.forEach(trie::add)
            return trie
        }
    }
}
