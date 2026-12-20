# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M3
COMPLETED_MILESTONES: [M1, M2]
LAST_VERIFICATION: PASS (./scripts/verify.sh, 73 JVM tests, 0 failures, debug APK built)

## Completed This Beat (M2)
- Finished and validated the pure-Kotlin DNS packet layer in
  `app/src/main/java/com/adshield/app/dns/`:
  - `DnsTypes` / `ParsedIpPacket`: DNS type, class and flag constants, question/query models,
    IP version and transport enums.
  - `DnsMessageParser`: defensive header + QNAME/QTYPE/QCLASS parsing with bounds checks,
    compression-pointer support, loop protection, label/name length limits and `null` on
    malformed or truncated input.
  - `IpPacketParser`: IPv4/IPv6 UDP and TCP extraction from TUN buffers, IPv4 options,
    IPv6 extension-header walking (hop-by-hop, routing, fragment, AH, destination options),
    first-fragment-only policy and strict length validation.
  - `IpUdpResponseBuilder`: swapped-address/port UDP responses with a valid IPv4 header
    checksum and IPv4/IPv6 UDP pseudo-header checksums.
  - `Checksums`: RFC 1071 one's-complement checksum plus IPv4/IPv6 UDP pseudo-headers.
  - `DnsResponseSynthesizer`: instant blocked replies (`0.0.0.0` for A, `::` for AAAA,
    NXDOMAIN mode, empty NOERROR for other types, TTL 60s, 0xC00C answer name pointer).
  - `DnsTcpFraming`: RFC 1035 length-prefixed DNS-over-TCP framing/extraction.
  - `DnsTunPacketParser`: end-to-end TUN buffer -> IP -> UDP/TCP -> DNS query pipeline,
    rejecting DNS responses.
- Added 50 JVM wire-format tests in `app/src/test/java/com/adshield/app/dns/` using a
  hand-encoded packet builder (`DnsWireTestData`): A/AAAA/HTTPS/SVCB/CNAME parsing,
  compressed labels, pointer loops/out-of-range pointers, reserved label types, truncated
  headers/questions, offset parsing, checksum round-trips, IPv4/IPv6 UDP + TCP extraction,
  IPv6 extension headers, fragment rejection, IPv4 options, response synthesis and
  TCP framing, plus deterministic random-input fuzz tests that must never throw.
- Removed the stale `HELP_REQUEST.md` from the previously stuck beat.

## Modified Files
- M1: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `.gitignore`,
  Gradle wrapper files, `app/build.gradle.kts`, `app/proguard-rules.pro`,
  `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/{strings,themes}.xml`,
  `app/src/main/java/com/adshield/app/MainActivity.kt`,
  `app/src/main/java/com/adshield/app/filter/*.kt`,
  `app/src/main/assets/{default_blocklist,safe_allowlist}.txt`,
  `app/src/test/java/com/adshield/app/filter/*.kt`
- M2: `app/src/main/java/com/adshield/app/dns/{DnsTypes,ParsedIpPacket,DnsMessageParser,
  IpPacketParser,IpUdpResponseBuilder,Checksums,DnsResponseSynthesizer,DnsTcpFraming,
  DnsTunPacketParser}.kt`,
  `app/src/test/java/com/adshield/app/dns/{DnsWireTestData,DnsMessageParserTest,
  DnsResponseSynthesizerTest,ChecksumsTest,IpPacketParserTest,IpUdpResponseBuilderTest,
  DnsTcpFramingTest,DnsTunPacketParserTest}.kt`

## Verification Summary
`./scripts/verify.sh` → PASS:
- Static anti-brick/privacy invariants: no full-tunnel routes, no forbidden patterns.
- `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` produced.
- `testDebugUnitTest`: 73 tests, 0 failures, 0 errors.
  - New DNS suite (50): ChecksumsTest 6, DnsMessageParserTest 12, DnsResponseSynthesizerTest 7,
    DnsTcpFramingTest 4, DnsTunPacketParserTest 6, IpPacketParserTest 11, IpUdpResponseBuilderTest 4.
  - Existing filter suite (23): DomainFilterEngineTest 11, FilterRuleParserTest 5,
    SafeAllowlistTest 4, BundledBlocklistTest 3.

## Next Action
M3: `UpstreamDnsClient` (RFC 8484 DoH via OkHttp with Cloudflare/Quad9/Google presets,
secondary-DoH + socket-protected UDP fallback after a <=2500ms timeout, TTL-clamped
30s–300s LRU cache) and `ConnectivityWatchdog` (consecutive-failure tracking excluding
blocked domains, fail-open after 5 failures, captive-portal listener that pauses filtering).
Add OkHttp (and MockWebServer for tests) to `app/build.gradle.kts`, then gate with `./scripts/verify.sh`.

## Lessons Learned
- Rule sources are multi-line text blobs: the engine must split each source by lines
  before parsing, otherwise a whole asset file is treated as one comment line.
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and `fd00:111:222::1/128`); never route `0.0.0.0/0`.
- Keep `YouTubeAdSkipAccessibilityService` strictly scoped to `com.google.android.youtube` in XML config.
- Single-label domains must be rejected as rules (`io` would block a whole TLD); bare IPs
  must be rejected as domains.
- DNS wire tests should encode packets from the RFC layouts by hand (not via production code)
  and verify checksums by recomputing over the finished packet: a correct checksum yields 0.
- Kotlin `byteArrayOf(...)` needs `.toByte()` for literals above 127 (e.g. IPv4 octet 222).
- DNS-over-TCP payloads start with a 2-byte length prefix; incomplete or zero-length frames
  must be dropped, never parsed as a message.
- Compression pointers must be loop-protected with a visited-offset set; malformed pointers
  return null instead of throwing.
