package com.adshield.app.filter

/**
 * Parses hosts-format lines (`0.0.0.0 ad.example.com`) and AdGuard domain
 * rules (`||ad.example.com^`, `@@||safe.example.com^`).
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

    fun parse(lines: Sequence<String>): ParsedRules {
        val blocked = LinkedHashSet<String>()
        val exceptions = LinkedHashSet<String>()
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
                    exceptions += rule.domain
                } else {
                    blocked += rule.domain
                }
                continue
            }

            // Cosmetic rules (`example.com##.ad`) must never be read as domains.
            if (line.contains("##") || line.contains("#@#") || line.contains("#?#") || line.contains("#$#")) {
                ignored++
                continue
            }

            val hostsPart = line.substringBefore('#').trim()
            if (hostsPart.isEmpty()) continue
            val tokens = hostsPart.split(Regex("\\s+"))

            // Hosts format: "<ip> <host> [<host> ...]".
            if (tokens.size >= 2 && DomainNormalizer.isIpAddress(tokens[0])) {
                var added = false
                for (token in tokens.drop(1)) {
                    val domain = DomainNormalizer.normalize(token) ?: continue
                    blocked += domain
                    added = true
                }
                if (!added) ignored++
                continue
            }

            // Plain domain line.
            val domain = DomainNormalizer.normalize(tokens[0])
            if (domain == null) ignored++ else blocked += domain
        }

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
