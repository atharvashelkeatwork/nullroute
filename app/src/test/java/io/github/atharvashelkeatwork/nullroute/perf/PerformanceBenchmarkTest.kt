package io.github.atharvashelkeatwork.nullroute.perf

import io.github.atharvashelkeatwork.nullroute.dns.BlockedResponseMode
import io.github.atharvashelkeatwork.nullroute.dns.DnsWireTestData
import io.github.atharvashelkeatwork.nullroute.filter.DomainFilterEngine
import io.github.atharvashelkeatwork.nullroute.filter.DomainNormalizer
import io.github.atharvashelkeatwork.nullroute.filter.FilterRuleParser
import io.github.atharvashelkeatwork.nullroute.filter.RuleSetAssembler
import io.github.atharvashelkeatwork.nullroute.upstream.UpstreamResolution
import io.github.atharvashelkeatwork.nullroute.vpn.DnsQueryProcessor
import io.github.atharvashelkeatwork.nullroute.vpn.DnsTunEngine
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * On-demand microbenchmarks for the DNS/filter hot paths.
 *
 * Run with:
 *   ./gradlew :app:testDebugUnitTest --tests "*PerformanceBenchmarkTest*" \
 *     -Dnullroute.bench=true --info | grep BENCH
 *
 * Gated by -Dnullroute.bench so normal verification stays fast.
 */
class PerformanceBenchmarkTest {

    @Test
    fun benchmarkFilterAndPacketPipeline() {
        assumeTrue(
            "Set NULLROUTE_BENCH=true to run benchmarks",
            System.getenv("NULLROUTE_BENCH") == "true" || System.getProperty("nullroute.bench") == "true",
        )

        val ruleCount = 300_000
        val lines = buildRuleLines(ruleCount)
        val text = lines.joinToString("\n")

        measure("normalize_300k", ruleCount) {
            var ok = 0
            for (i in 0 until ruleCount) {
                if (DomainNormalizer.normalize("ads$i.example-${i % 97}.com") != null) ok++
            }
            check(ok == ruleCount)
        }

        measure("parseInto_300k", ruleCount) {
            var seen = 0
            FilterRuleParser.parseInto(lines.asSequence(), { seen++ }, {})
            check(seen == ruleCount)
        }

        val memBefore = usedHeapMb()
        val engine = measure("engine_build_300k", 1) {
            DomainFilterEngine(
                RuleSetAssembler.assemble(
                    safeAllowlistText = "safe.example.com\n",
                    bundledBlocklistText = "bundled.example.com\n",
                    downloadedBlocklists = listOf(text),
                ),
            )
        }
        val memAfter = usedHeapMb()
        println("BENCH name=engine_heap_MB value=${"%.1f".format(memAfter - memBefore)}")
        println("BENCH name=engine_rule_count value=${engine.ruleCount}")

        val domains = List(100_000) { i ->
            if (i % 2 == 0) "ads${i / 2}.example-${(i / 2) % 97}.com" else "clean$i.example.org"
        }
        measure("evaluate_100k", domains.size) {
            var blocked = 0
            for (domain in domains) if (engine.isBlocked(domain)) blocked++
            check(blocked == 50_000)
        }

        val processor = DnsQueryProcessor(
            filterEngine = engine,
            blockedResponseMode = BlockedResponseMode.ZERO_ADDRESS,
        )
        val tunEngine = DnsTunEngine(processor)
        val queries = List(10_000) { i ->
            val dns = if (i % 2 == 0) {
                DnsWireTestData.dnsQuery(name = "ads${i / 2}.example-${(i / 2) % 97}.com")
            } else {
                DnsWireTestData.dnsQuery(name = "clean$i.example.org")
            }
            DnsWireTestData.ipv4Udp(dns)
        }
        val allowedResponse = DnsWireTestData.dnsQuery(name = "ok").also {
            it[2] = (it[2].toInt() or 0x80).toByte()
        }
        val resolve: suspend (ByteArray) -> UpstreamResolution = {
            UpstreamResolution.Success(allowedResponse, source = "bench")
        }
        measure("packet_handle_10k", queries.size) {
            var answered = 0
            kotlinx.coroutines.runBlocking {
                for (packet in queries) {
                    answered += tunEngine.handle(packet, resolve = resolve).packets.size
                }
            }
            check(answered == queries.size)
        }
    }

    private fun buildRuleLines(count: Int): List<String> {
        val lines = ArrayList<String>(count + 500)
        repeat(500) { lines.add("# comment $it") }
        for (i in 0 until count) {
            val domain = "ads$i.example-${i % 97}.com"
            when (i % 3) {
                0 -> lines.add("0.0.0.0 $domain")
                1 -> lines.add("||$domain^")
                else -> lines.add(domain)
            }
        }
        return lines
    }

    private fun usedHeapMb(): Double {
        System.gc()
        Thread.sleep(30)
        val runtime = Runtime.getRuntime()
        return ((runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0))
    }

    private inline fun <T> measure(name: String, ops: Int, block: () -> T): T {
        // Warmup
        val warm = block()
        val start = System.nanoTime()
        val result = block()
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        val perOpUs = (elapsedMs * 1000.0) / ops
        println(
            "BENCH name=$name ms=${"%.1f".format(elapsedMs)} " +
                "us_per_op=${"%.3f".format(perOpUs)} ops_per_sec=${"%.0f".format(ops / (elapsedMs / 1000.0))}",
        )
        return result
    }
}
