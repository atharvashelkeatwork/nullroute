package io.github.atharvashelkeatwork.nullroute.filter

/**
 * Parses hosts-format lines (`0.0.0.0 ad.example.com`), AdGuard domain rules
 * (`||ad.example.com^`, `@@||safe.example.com^`) and plain domain lists
 * (`ad.example.com`, `*.ad.example.com`).
 *
 * Unsupported rule kinds (regex, path rules, wildcards, cosmetics, …) are
 * counted and skipped instead of being interpreted incorrectly.
 */
internal object FilterRuleParser {

    data class ParsedRules(
        val blocked: List<String> = emptyList(),
        val exceptions: List<String> = emptyList(),
        val ignored: Int = 0,
    ) {
        val isEmpty: Boolean get() = blocked.isEmpty() && exceptions.isEmpty()
    }

    private data class AdGuardRule(val domain: String, val exception: Boolean)

    private val WHITESPACE = Regex("\\s+")

    /**
     * Streams [lines] into the two callbacks without materializing the whole
     * list in memory. Returns the number of unsupported rules.
     */
    fun parseInto(
        lines: Sequence<String>,
        onBlocked: (String) -> Unit,
        onException: (String) -> Unit,
    ): Int {
        var ignored = 0

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) continue

            // AdGuard block rules / exceptions.
            if (line.startsWith("@@") || line.startsWith("||")) {
                val rule = parseAdGuardRule(line)
                if (rule == null) {
                    ignored++
                } else if (rule.exception) {
                    onException(rule.domain)
                } else {
                    onBlocked(rule.domain)
                }
                continue
            }

            // Cosmetic rules (`example.com##.ad`) must never be read as domains.
            if (line.contains("##") || line.contains("#@#") ||
                line.contains("#?#") || line.contains("#$#")
            ) {
                ignored++
                continue
            }

            val hostsPart = line.substringBefore('#').trim()
            if (hostsPart.isEmpty()) continue
            val tokens = hostsPart.split(WHITESPACE)

            // Hosts format: "<ip> <host> [<host> ...]".
            if (tokens.size >= 2 && DomainNormalizer.isIpAddress(tokens[0])) {
                var added = false
                for (index in 1 until tokens.size) {
                    val domain = DomainNormalizer.normalize(tokens[index]) ?: continue
                    onBlocked(domain)
                    added = true
                }
                if (!added) ignored++
                continue
            }

            // Plain domain line (also covers `*.example.com` / `.example.com`).
            val domain = DomainNormalizer.normalize(tokens[0])
            if (domain == null) ignored++ else onBlocked(domain)
        }

        return ignored
    }

    fun parse(lines: Sequence<String>): ParsedRules {
        val blocked = LinkedHashSet<String>()
        val exceptions = LinkedHashSet<String>()
        val ignored = parseInto(lines, blocked::add, exceptions::add)
        return ParsedRules(blocked.toList(), exceptions.toList(), ignored)
    }

    fun parse(text: String): ParsedRules = parse(text.lineSequence())

    private fun parseAdGuardRule(line: String): AdGuardRule? {
        var body = line
        val exception = body.startsWith("@@")
        if (exception) body = body.removePrefix("@@")
        if (!body.startsWith("||")) return null
        body = body.removePrefix("||")
        body = body.substringBefore('$') // strip modifiers such as $third-party
        body = body.removeSuffix("^")
        val domain = DomainNormalizer.normalize(body) ?: return null
        return AdGuardRule(domain, exception)
    }
}
