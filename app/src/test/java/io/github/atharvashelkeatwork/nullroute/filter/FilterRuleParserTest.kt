package io.github.atharvashelkeatwork.nullroute.filter

import org.junit.Assert.assertEquals
import org.junit.Test

class FilterRuleParserTest {

    @Test
    fun `parses hosts adguard plain and wildcard formats`() {
        val parsed = FilterRuleParser.parse(
            """
            # hosts comment
            ! adguard comment
            0.0.0.0 a.example.com b.example.com # inline comment
            ||c.example.com^
            @@||d.example.com^
            e.example.com
            *.f.example.com
            .g.example.com
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                "a.example.com",
                "b.example.com",
                "c.example.com",
                "e.example.com",
                "f.example.com",
                "g.example.com",
            ),
            parsed.blocked,
        )
        assertEquals(listOf("d.example.com"), parsed.exceptions)
        assertEquals(0, parsed.ignored)
    }

    @Test
    fun `skips cosmetic regex and malformed rules`() {
        val parsed = FilterRuleParser.parse(
            """
            example.com##.ad-banner
            example.com#@#.ad-banner
            /ad[0-9]+/
            ||broken
            0.0.0.0
            """.trimIndent(),
        )

        assertEquals(emptyList<String>(), parsed.blocked)
        assertEquals(emptyList<String>(), parsed.exceptions)
        assertEquals(5, parsed.ignored)
    }

    @Test
    fun `strips adguard modifiers`() {
        val parsed = FilterRuleParser.parse("||tracker.example.net^\$third-party")

        assertEquals(listOf("tracker.example.net"), parsed.blocked)
    }

    @Test
    fun `deduplicates rules`() {
        val parsed = FilterRuleParser.parse(
            """
            ad.example.com
            0.0.0.0 ad.example.com
            ||ad.example.com^
            """.trimIndent(),
        )

        assertEquals(listOf("ad.example.com"), parsed.blocked)
    }

    @Test
    fun `rejects single label rules`() {
        val parsed = FilterRuleParser.parse("com")

        assertEquals(emptyList<String>(), parsed.blocked)
        assertEquals(1, parsed.ignored)
    }
}
