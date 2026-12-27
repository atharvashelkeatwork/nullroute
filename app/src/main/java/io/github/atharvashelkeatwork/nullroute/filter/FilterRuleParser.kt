package io.github.atharvashelkeatwork.nullroute.filter

/**
 * Parses hosts-format lines (`0.0.0.0 ad.example.com`), AdGuard domain rules
 * (`||ad.example.com^`, `@@||safe.example.com^`) and plain domain lists
 * (`ad.example.com`, `*.ad.example.com`).
 *
 * Unsupported rule kinds (regex, path rules, wildcards, cosmetics, …) are
 * counted and skipped instead of being interpreted incorrectly.
 *
 * All scanning is done by index over the input line: no regex engine, no
 * `split()` lists, and no trimmed copies for the common single-domain line.
 */
internal object FilterRuleParser {

    data class ParsedRules(
        val blocked: List<String> = emptyList(),
        val exceptions: List<String> = emptyList(),
        val ignored: Int = 0,
    ) {
        val isEmpty: Boolean get() = blocked.isEmpty() && exceptions.isEmpty()
    }

    /**
     * Streams [lines] into the two callbacks without materializing the whole
     * list in memory. Returns the number of unsupported rules.
     *
     * [isActive] lets a long list install check for coroutine cancellation
     * between lines without throwing from the parser itself.
     */
    fun parseInto(
        lines: Sequence<String>,
        onBlocked: (String) -> Unit,
        onException: (String) -> Unit,
        isActive: () -> Boolean = { true },
    ): Int {
        var ignored = 0
        var lineNumber = 0

        for (rawLine in lines) {
            if ((lineNumber++ and 63) == 0 && !isActive()) return ignored

            val start = trimStart(rawLine)
            val end = trimEnd(rawLine, rawLine.length)
            if (start >= end) continue
            val first = rawLine[start]
            if (first == '#' || first == '!') continue

            // AdGuard block rules / exceptions.
            if (startsWith(rawLine, start, end, "@@") || startsWith(rawLine, start, end, "||")) {
                val domain = parseAdGuardRule(rawLine, start, end)
                if (domain == null) {
                    ignored++
                } else if (startsWith(rawLine, start, end, "@@")) {
                    onException(domain)
                } else {
                    onBlocked(domain)
                }
                continue
            }

            // Cosmetic rules (`example.com##.ad`) must never be read as domains.
            if (hasCosmeticMarker(rawLine, start, end)) {
                ignored++
                continue
            }

            // Drop inline comments and trailing whitespace.
            var hostsEnd = end
            for (i in start until end) {
                if (rawLine[i] == '#') {
                    hostsEnd = trimEnd(rawLine, i)
                    break
                }
            }
            if (hostsEnd <= start) continue

            // First whitespace-delimited token.
            val firstEnd = nextSpace(rawLine, start, hostsEnd)
            if (firstEnd < hostsEnd && DomainNormalizer.isIpAddress(rawLine, start, firstEnd)) {
                // Hosts format: "<ip> <host> [<host> ...]".
                var added = false
                var pos = nextNonSpace(rawLine, firstEnd, hostsEnd)
                while (pos < hostsEnd) {
                    val tokEnd = nextSpace(rawLine, pos, hostsEnd)
                    val domain = DomainNormalizer.normalize(rawLine.substring(pos, tokEnd))
                    if (domain != null) {
                        onBlocked(domain)
                        added = true
                    }
                    pos = nextNonSpace(rawLine, tokEnd, hostsEnd)
                }
                if (!added) ignored++
                continue
            }

            val domain = if (firstEnd == hostsEnd) {
                // Single-token line: no substring needed for the common case.
                DomainNormalizer.normalize(rawLine.substring(start, end))
            } else {
                DomainNormalizer.normalize(rawLine.substring(start, firstEnd))
            }
            if (domain == null) ignored++ else onBlocked(domain)
        }

        return ignored
    }

    /** Counts valid blocked/exception rules without retaining any of them. */
    fun count(lines: Sequence<String>, isActive: () -> Boolean = { true }): Int {
        var valid = 0
        parseInto(
            lines = lines,
            onBlocked = { valid++ },
            onException = { valid++ },
            isActive = isActive,
        )
        return valid
    }

    fun parse(lines: Sequence<String>): ParsedRules {
        val blocked = LinkedHashSet<String>()
        val exceptions = LinkedHashSet<String>()
        val ignored = parseInto(lines, blocked::add, exceptions::add)
        return ParsedRules(blocked.toList(), exceptions.toList(), ignored)
    }

    fun parse(text: String): ParsedRules = parse(text.lineSequence())

    private fun parseAdGuardRule(line: String, start: Int, end: Int): String? {
        var from = start
        var to = end
        if (startsWith(line, from, to, "@@")) from += 2
        if (!startsWith(line, from, to, "||")) return null
        from += 2

        // Strip modifiers such as `$third-party`.
        for (i in from until to) {
            if (line[i] == '$') {
                to = i
                break
            }
        }
        if (to > from && line[to - 1] == '^') to--
        if (to <= from) return null
        return DomainNormalizer.normalize(line.substring(from, to))
    }

    private fun trimStart(line: String): Int {
        var start = 0
        val end = line.length
        while (start < end && line[start] <= ' ') start++
        return start
    }

    private fun trimEnd(line: String, end: Int): Int {
        var result = end
        while (result > 0 && line[result - 1] <= ' ') result--
        return result
    }

    private fun nextSpace(line: String, start: Int, end: Int): Int {
        var pos = start
        while (pos < end && line[pos] > ' ') pos++
        return pos
    }

    private fun nextNonSpace(line: String, start: Int, end: Int): Int {
        var pos = start
        while (pos < end && line[pos] <= ' ') pos++
        return pos
    }

    private fun startsWith(line: String, start: Int, end: Int, prefix: String): Boolean {
        if (end - start < prefix.length) return false
        for (i in prefix.indices) {
            if (line[start + i] != prefix[i]) return false
        }
        return true
    }

    private fun hasCosmeticMarker(line: String, start: Int, end: Int): Boolean {
        var i = start
        while (i < end) {
            if (line[i] == '#' && i + 1 < end) {
                val next = line[i + 1]
                if (next == '#') return true
                if ((next == '@' || next == '?' || next == '$') && i + 2 < end && line[i + 2] == '#') {
                    return true
                }
            }
            i++
        }
        return false
    }
}
