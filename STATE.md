# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M4
COMPLETED_MILESTONES: [M1, M2, M3]
LAST_VERIFICATION: PASS (./scripts/verify.sh, 118 JVM tests, 0 failures, debug APK built)

## Completed This Beat (M3)
- Added the upstream DNS layer in `app/src/main/java/com/adshield/app/upstream/`:
  - `DohPreset`: Cloudflare `1.1.1.1`, Quad9 `9.9.9.9`, Google `8.8.8.8` DoH URLs,
    secondary-resolver selection and lookup by IP/URL.
  - `DohTransport` + `OkHttpDohTransport`: RFC 8484 wire-format POST
    (`application/dns-message`), bounded OkHttp client whose connect/read/write/call
    timeouts all respect the 2500 ms anti-brick cap.
  - `DnsUpstream`, `DohUpstream`, `UdpDnsUpstream` and `SocketProtector`: UDP fallback
    protects the socket before sending and aborts if protection fails; responses are
    validated by transaction ID and QR flag.
  - `UpstreamDnsClient`: cache-first resolution over primary DoH -> secondary DoH ->
    UDP `1.1.1.1` -> UDP `9.9.9.9`, per-attempt `withTimeout` (hard-capped at 2500 ms),
    returns `UpstreamResolution.Success`/`Failure` instead of throwing on upstream errors.
  - `DnsResponseMeta` + `DnsResponseValidator`: compression-safe record walking,
    rcode/min-TTL extraction (OPT excluded), query/response matching.
  - `DnsResponseCache`: synchronized access-order LRU, TTL clamped 30 s–300 s,
    zero-TTL and error responses never cached, cached responses patched to the
    incoming transaction ID and question-name casing.
  - `ConnectivityWatchdog` + `WatchdogState`: consecutive-failure tracking that ignores
    blocked domains, fail-open after 5 failures with success recovery, captive-portal
    pause/resume state exposed as a `StateFlow`.
  - `CaptivePortalMonitor`: Android `ConnectivityManager` adapter feeding
    `NET_CAPABILITY_CAPTIVE_PORTAL` / `NET_CAPABILITY_VALIDATED` into the watchdog.
- Added 45 JVM tests in `app/src/test/java/com/adshield/app/upstream/` covering cache
  hits/expiry/TTL clamps/LRU eviction/ID and casing patching, DoH fallback order,
  timeout fallback, mismatched-ID rejection, watchdog thresholds and blocked-domain
  exclusion, captive-portal transitions, UDP exchange/protection/timeout/mismatch and a
  real OkHttp + MockWebServer DoH round-trip including HTTP-error and read-timeout paths.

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
- M3: `app/build.gradle.kts` (OkHttp 4.12.0, coroutines-android 1.8.0, MockWebServer test),
  `app/src/main/AndroidManifest.xml` (INTERNET, ACCESS_NETWORK_STATE),
  `app/src/main/java/com/adshield/app/upstream/{DohPreset,DohTransport,OkHttpDohTransport,
  DnsUpstream,DnsResponseMeta,DnsResponseCache,UpstreamDnsClient,ConnectivityWatchdog,
  CaptivePortalMonitor}.kt`,
  `app/src/test/java/com/adshield/app/upstream/{UpstreamTestData,DohPresetTest,
  DnsResponseMetaTest,DnsResponseCacheTest,UpstreamDnsClientTest,ConnectivityWatchdogTest,
  UdpDnsUpstreamTest,OkHttpDohTransportTest}.kt`

## Verification Summary
`./scripts/verify.sh` → PASS:
- Static anti-brick/privacy invariants: no full-tunnel routes, no forbidden patterns.
- `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` produced.
- `testDebugUnitTest`: 118 tests, 0 failures, 0 errors.
  - New upstream suite (45): UpstreamDnsClientTest 11, DnsResponseCacheTest 10,
    ConnectivityWatchdogTest 8, DnsResponseMetaTest 6, UdpDnsUpstreamTest 4,
    DohPresetTest 3, OkHttpDohTransportTest 3.
  - Existing suites (73): DNS wire layer 50, filter engine 23.

## Next Action
M4: `AdShieldVpnService` (foreground service with pause/resume notification, strictly
DNS-only TUN routes `10.111.222.1/32` and `fd00:111:222::1/128`, local addresses
`10.111.222.2/32` and `fd00:111:222::2/128`, `addDisallowedApplication(packageName)`),
wiring `DnsTunPacketParser` -> `DomainFilterEngine` -> `DnsResponseSynthesizer` /
`UpstreamDnsClient`, `VpnService.protect` as the `SocketProtector` (including a protected
OkHttp socket factory for DoH), Wi-Fi/cellular handoff handling, opt-in boot receiver and
Quick Settings tile. Then gate with `./scripts/verify.sh`.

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
- Cached DNS responses are tied to the original transaction ID: always patch the ID (and the
  question-name bytes, same wire length by construction) before serving a cache hit.
- Never cache SERVFAIL/REFUSED or zero-TTL answers, or one outage gets pinned in the cache.
- `./scripts/verify.sh` greps source text for `VpnService`: a mere comment mentioning it
  trips the self-exclusion invariant before the real service exists. Keep such comments
  generic until M4 adds the service together with `addDisallowedApplication`.
