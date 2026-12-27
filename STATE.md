# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: none (M1-M12 complete + boot/activation + perf + local split-DNS 1.1.0)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9, M10, M11, M12]
LAST_VERIFICATION: PASS (./scripts/verify.sh --final)

## This Beat — Completed Work (Reboot Auto-Start & Activation Delay Fixes)
- Diagnosed the two reported bugs: (1) `VpnBootReceiver` only handled
  `BOOT_COMPLETED`, was suppressed by a stale `pausedByUser` flag, and gave up
  on a single `startForegroundService` failure with no retry; foreground FGS
  type had no fallback on OEMs denying `systemExempted`. (2)
  `NullRouteVpnService.initialize()` synchronously parsed all downloaded remote
  lists (hundreds of thousands of rules) into the trie BEFORE `establishTun()`,
  delaying TUN activation for seconds while `ProtectionHero` showed a blind
  2.5s optimistic ACTIVE state that snapped back to STANDBY.
- Split rule loading into `FilterRuleProvider.buildFast()` (bundled assets ~1 KB
  + user rules) and `build()` (all enabled downloaded lists). The TUN now comes
  up immediately with fast rules; `DnsQueryProcessor.replaceFilterEngine()`
  atomically swaps in the full engine (volatile field) in the background with
  a generation guard, first for cached lists and again after missing lists are
  downloaded. Remote sync completion triggers `ACTION_RELOAD_RULES` without
  tearing down the tunnel.
- Added authoritative activation status (`VpnStatus.starting`,
  `activationFailed`, `VpnStatusHolder.onStarting()` / `onStartFailed()`) and
  replaced the optimistic 2.5s timer in `ProtectionHero` with real "◌ ACTIVATING"
  progress, a failure warning card, and disabled repeated taps while starting.
- Added `BootStartPolicy` (pure, unit-tested): on `BOOT_COMPLETED` with
  `autoStartOnBoot`, clears a stale per-session pause and starts protection.
  `VpnBootReceiver` falls back to `startService` if foreground start is rejected.
- Added bounded TUN establishment retry (0s/1s/3s/8s) while keeping the FGS
  alive, plus a `stopped` flag so a stop/revoke can never be resurrected by a
  pending retry. `startForegroundNotification()` tries `systemExempted` then
  `specialUse` on API 34+; manifest declares both types and the required
  `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`.
- Added an "Always-on VPN" setup row in DashboardScreen that opens Android VPN
  settings for guaranteed boot/auto-start across OEM restrictions.
- Added JVM unit tests for boot decisions, starting/failed status transitions,
  live engine swapping, and boot-safe FGS manifest declarations.

## This Beat — Completed Work (Performance Optimization, evidence-based)
- Audited with 3 parallel read-only sub-agents (TUN hot path, filter loading,
  upstream/UI) and benchmarked before/after with a gated JVM benchmark
  (`PerformanceBenchmarkTest`, `NULLROUTE_BENCH=true`). 300k rules, same JVM:
  normalize 0.71→~0.08-0.19 µs/op, parseInto 0.80→~0.27-0.55 µs/op, engine
  build 457→144-225 ms, engine heap 105→54 MB, evaluate 2.07→~0.6-1.0 µs/op.
  A blanket 100x is not achievable: the remaining per-query cost is dominated
  by network round-trips (cached in `DnsResponseCache`) and mandatory
  packet/checksum work; measured local gains are 2-9x per component.
- `DomainNormalizer`: single-scan zero-allocation ASCII fast path (no
  `split('.')`, no per-label regex); IDN path only for non-ASCII.
  `FilterRuleParser`: index-based scanning, no Regex split per line, streaming
  `count()` for install validation.
- `DomainSuffixTrie` → flat open-addressed suffix hash index + one-pass
  `SuffixHashChain` rolling hash shared by all six tries in
  `DomainFilterEngine.evaluate` (zero label allocations per query).
- Rule loading streams list files one line at a time
  (`DomainFilterEngine.fromFiles`, IO dispatcher, cooperative cancellation);
  `FilterListStore.install` stream-counts and chunk-writes instead of copying
  a 50 MB byte array.
- TUN reader: bounded `Channel(128)` + 64 fixed workers (was
  launch-per-packet before the semaphore → unbounded queued coroutines);
  excess packets dropped instead of growing memory. Network-change cache/TLS
  flush debounced to 2s.
- Upstream/UI: OkHttp calls are cancelled on coroutine timeout, in-call retry
  disabled (fallback chain already covers it within 2500 ms), DoH body capped
  at 64 KB; `DnsResponseCache` parses/patches outside its lock; root Compose
  tree no longer recomposes per DNS query (`withoutCounters()` +
  `derivedStateOf`, logs collected only in Logs tab, counters collected only
  in the stat strip, stable callbacks, theme `SideEffect`→`LaunchedEffect`);
  `QueryLogStore.record` avoids redundant lowercase/list copies.

## Modified Files
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/MainActivity.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/filter/FilterRuleProvider.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/ui/DashboardScreen.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/ui/NullRouteApp.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/vpn/BootStartPolicy.kt` (new)
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/vpn/DnsQueryProcessor.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/vpn/NullRouteVpnService.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/vpn/VpnBootReceiver.kt`
- `app/src/main/java/io/github/atharvashelkeatwork/nullroute/vpn/VpnStatus.kt`
- `app/src/test/java/io/github/atharvashelkeatwork/nullroute/MainActivityManifestTest.kt`
- `app/src/test/java/io/github/atharvashelkeatwork/nullroute/vpn/BootStartPolicyTest.kt` (new)
- `app/src/test/java/io/github/atharvashelkeatwork/nullroute/vpn/DnsQueryProcessorTest.kt`
- `app/src/test/java/io/github/atharvashelkeatwork/nullroute/vpn/VpnStatusHolderTest.kt`
- Split-DNS beat: `vpn/LocalSplitDns.kt`, `upstream/LocalMdnsResolver.kt`,
  `dns/DnsResponseSynthesizer.kt`, `vpn/DnsQueryProcessor.kt`,
  `vpn/VpnPreferences.kt`, `vpn/VpnStatus.kt`, `vpn/NullRouteVpnService.kt`,
  `ui/DashboardScreen.kt`, `ui/NullRouteApp.kt`, `MainActivity.kt`,
  `app/build.gradle.kts` (1.1.0), tests `LocalSplitDnsConfigTest`,
  `LocalMdnsResolverTest`, extended `DnsQueryProcessorTest`.
- Perf beat: `filter/DomainNormalizer.kt`, `filter/FilterRuleParser.kt`,
  `filter/DomainSuffixTrie.kt`, `filter/DomainFilterEngine.kt`,
  `filter/FilterListStore.kt`, `filter/ImmutableSafeAllowlist.kt`,
  `log/QueryLog.kt`, `ui/LogsScreen.kt`, `upstream/DnsResponseCache.kt`,
  `upstream/OkHttpDohTransport.kt`, `test/.../perf/PerformanceBenchmarkTest.kt` (new)
- `STATE.md`, `.loop-commit-msg`

## Verification Summary
- `./scripts/verify.sh` → PASS (static invariants, assembleDebug, testDebugUnitTest)
- `./scripts/verify.sh --final` → PASS: all final checks succeeded, APK ready at
  `app/build/outputs/apk/debug/nullroute-debug.apk`
- `testDebugUnitTest` → 273 tests, 0 failures, 0 errors, 1 skipped (gated benchmark)
- Anti-brick invariants confirmed: DNS-only TUN routes (`10.111.222.1/32`,
  `fd00:111:222::1/128`), `addDisallowedApplication(packageName)` +
  `protect(socket)`, <=2500ms upstream timeout / 5-failure fail-open, captive
  portal guard, zero AccessibilityService, zero POST_NOTIFICATIONS.

## This Beat — Completed Work (Local Split-DNS, v1.1.0)
- `LocalSplitDnsConfig` + `VpnPreferences` (`localSplitDnsEnabled` default
  false, `localDomainSuffix` default `home.arpa`, `localTargetHost` default
  `hp-homeserver.local` or literal IPv4). `DnsQueryProcessor` intercepts
  matching QNAMEs before blocklist/upstream: `A` synthesizes NOERROR with the
  LAN IP (TTL 30s, `DnsResponseSynthesizer.synthesizeA`), AAAA/HTTPS/other
  get empty NOERROR NODATA (`synthesizeNoData`), failures return NXDOMAIN —
  `.home.arpa` never leaks to public DoH; outcomes log as ALLOWED/FAILED
  with `local:` details via new `QueryOutcome.Local`.
- `LocalMdnsResolver` (upstream/): literal-IPv4 bypass; protected
  `DatagramSocket` mDNS queries to `224.0.0.251:5353` with QU bit QCLASS
  `0x8001` (unicast replies, no multicast lock needed on hotspot),
  TTL 1, per-interface binding over private-IPv4 interfaces excluding
  `tun*`/`rmnet*`/`ccmni*` with `swlan*` > `ap*` > `wlan*` priority, 800 ms
  timeout, 30 s in-memory cache. Cache cleared in
  `NullRouteVpnService.onNetworkChanged`, on pipeline teardown/restart
  (settings changes), with pure/testable encode+answer-parse helpers.
- UI: "Local split DNS" dashboard card (toggle, suffix + target text fields
  with Save, last resolved IP from `VpnStatus.localResolvedIp`, Test Resolve
  via service action `ACTION_TEST_LOCAL_DNS` using the protected resolver).
- Tests: 21 new JVM tests (suffix matching, A/NODATA/NXDOMAIN interception,
  literal bypass, QU encoding, answer parsing, interface selection, fake-
  socket resolve + 30 s cache + clear). Suite: 273 tests green.
- Version bumped to 1.1.0 (versionCode 3), tag `v1.1.0`.

## Release Artifacts Convention
- Tag `v1.0.1` (commit `01edf7d`) is pushed. Signed release artifacts live
  in `~/Projects/nullroute-private/` (outside the repo), NEVER in `/tmp`,
  organized one folder per release under `release/nullroute vX.Y.Z/`:
  v1.0.1 assets in `release/nullroute v1.0.1/` (`nullroute-v1.0.1.apk`
  + `.idsig`, `.sha256`; aligned pre-sign intermediates are deleted after
  signing so each release folder holds exactly one APK), keystore
  `nullroute-release.jks` at the private
  root, signing procedure in that dir's `RELEASES.md`. A rescan verified
  no artifacts remain in `/tmp`, Downloads, Desktop, or the repo.
  Future releases: bump version, verify, tag, sign with outputs directly
  into `~/Projects/nullroute-private/release/nullroute vX.Y.Z/`, then
  attach to the GitHub Release.

## Next Action
None — all milestones M1-M12 are complete, the reported boot and activation
bugs are fixed, performance work is benchmarked, and the final gate passes.
