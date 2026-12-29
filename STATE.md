# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: none (M1-M12 complete + watchdog self-heal 1.0.4)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9, M10, M11, M12]
LAST_VERIFICATION: PASS (./scripts/verify.sh --final)

## This Beat — Completed Work (Watchdog Self-Heal, v1.0.4)
- Root cause of "stops randomly with no reboot": a deadlock in the
  fail-open path. 5 consecutive upstream failures paused protection
  (`UPSTREAM_FAILURE`), but (a) resuming required a fresh
  VALIDATED-capabilities event that may never fire again, and
  (b) `resumeProtection()` never reset the watchdog, so
  `establishWithRetry`'s failOpen guard skipped establishment and
  `ensureStarted`'s finally block then stopped the service entirely.
- Fix: validated-network events clear the latch (`onUpstreamSuccess`),
  `resumeProtection()` resets the watchdog before re-establishing,
  `ensureStarted` no longer stopSelf()s out from under a pause, and a
  15s self-heal timer (`scheduleWatchdogResume`) auto-resumes
  upstream-failure pauses (re-tripping if the upstream is still down);
  user pauses never auto-resume. Boot establish retries extended with a
  60s step (attempts out to ~117s). Dashboard gains a Battery card
  (unrestricted status + settings shortcut) for OEM background kills.
- Version bumped to 1.0.4 (versionCode 5), tag `v1.0.4`.

## Previous Beat — Completed Work (Auto-Connect & Violation-Only Guardrails, v1.0.3)
- Root cause of "system shows the VPN connected but nullroute does not
  reconnect": `autoStartOnBoot` defaulted OFF (a separate toggle nobody
  flipped), the boot receiver was `exported=false`, a stale
  `pausedByUser` survived into Always-on/cold starts and stranded the
  service PAUSED, and TUN establishment gave up after ~12s at boot.
- Auto-connect is now the default: `VpnPreferences.autoStartOnBoot`
  defaults ON (consent + turning protection on is the opt-in; an
  explicit OFF is stored and respected), `MainActivity.startVpn`/
  `resumeVpn` and the QS tile persist it ON, and `BootStartPolicy`
  reconnects on BOOT_COMPLETED, QUICKBOOT_POWERON and
  MY_PACKAGE_REPLACED (receiver now `exported=true`, and it skips the
  start when VPN consent is not granted). Cold starts
  (ACTION_START / null-intent Always-on restart) clear a stale pause
  when auto-start is on; establish retry backoff widened to ~57s.
- Guardrails are violation-only (`ui/GuardrailVisibility`): the Private
  DNS card shows only while Private DNS is active, the Always-on VPN
  hint shows only while auto-start is OFF, and the Chrome tip shows
  only until dismissed. When every setting follows, the guardrails
  section is just the "Start on boot" control. Top warning cards were
  already conditional and are unchanged.
- Version bumped to 1.0.3 (versionCode 4, above the withdrawn 1.1.0's
  code 3 so it installs over it). Signed (certificate
  `d0141c3b…` verified), installed over wireless ADB 2026-12-28 and
  verified on-device: ACTIVE auto-connected, 752,874 rules, HaGeZi
  Multi PRO "Updated Dec 28, 07:18 · 239,510 rules". Tagged `v1.0.3`
  and published as a GitHub Release with APK + sha256
  (`0303a645…b49839`); one APK in `release/nullroute v1.0.3/`.
- Follow-up fix (same unreleased 1.0.3): HaGeZi Multi PRO never updated
  because upstream restructured — the old jsDelivr
  `@latest/domains/pro.txt` URL returns HTTP 403 (raw path 404). Pointed
  at the plain-domain successor
  `raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/pro-onlydomains.txt`
  (live-verified HTTP 200, 239,510 rules matching upstream's Pro count).
  Each catalog entry now carries a `rationale` shown in the Lists tab
  explaining why it was selected (two defaults, two heavily-overlapping
  optionals), plus a header note that defaults already cover most rules.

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
- `testDebugUnitTest` → 260 tests, 0 failures, 0 errors, 1 skipped (gated benchmark)
- Anti-brick invariants confirmed: DNS-only TUN routes (`10.111.222.1/32`,
  `fd00:111:222::1/128`), `addDisallowedApplication(packageName)` +
  `protect(socket)`, <=2500ms upstream timeout / 5-failure fail-open, captive
  portal guard, zero AccessibilityService, zero POST_NOTIFICATIONS.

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
v1.0.3 (auto-connect + violation-only guardrails + HaGeZi URL fix) is
committed, signed, installed on-device and released (tag `v1.0.3`).
