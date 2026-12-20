# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M5
COMPLETED_MILESTONES: [M1, M2, M3, M4]
LAST_VERIFICATION: PASS (./scripts/verify.sh, 173 JVM tests, 0 failures, debug APK built)

## Completed This Beat (M4)
- `vpn/AdShieldVpnService` (extends `VpnService`):
  - Foreground service with a low-priority ongoing notification and a Pause/Resume action.
  - Strictly DNS-only TUN: local addresses `10.111.222.2/32` and `fd00:111:222::2/128`,
    DNS servers `10.111.222.1` / `fd00:111:222::1`, and ONLY host routes to those two
    resolvers. No default route is ever added.
  - `addDisallowedApplication(packageName)` for self plus every user-bypassed package.
  - Upstream sockets are protected twice: `SocketProtector` for UDP and
    `ProtectingSocketFactory` for OkHttp/DoH.
  - Read loop on a dedicated thread feeding bounded coroutines; responses are written
    under a lock. A reader that dies unexpectedly tears the TUN down (fail open).
  - Wi-Fi/cellular handoff: the default-network callback clears the DNS cache, evicts
    OkHttp connections and re-follows the default underlying network.
  - Watchdog integration: after 5 consecutive upstream failures the TUN is closed so
    system DNS takes over again; protection resumes when the network is validated or
    the user taps Resume. Captive portals bypass filtering while keeping the TUN.
  - Boot opt-in (`VpnBootReceiver`) and Quick Settings tile (`AdShieldTileService`).
- Pure-Kotlin engine (all unit tested on the JVM):
  - `DnsQueryProcessor`: block locally / forward upstream / SERVFAIL on failure;
    `bypassFiltering` is consulted per query for captive portal and fail-open.
  - `DnsTunEngine`: TUN packet -> UDP response or TCP session -> response packets.
  - `DnsTcpSessionManager`: SYN-ACK, ISN reuse on retransmitted SYN, retransmission
    trimming, out-of-order re-ACK, FIN/RST, LRU eviction, idle expiry, and MTU-sized
    segmentation of large DNS-over-TCP answers.
  - `IpTcpResponseBuilder`: IPv4/IPv6 TCP packets with valid IP/TCP checksums.
  - `VpnTunConfig` (DNS-only route model), `VpnStatus`/`VpnStatusHolder` (counters,
    pause reasons, watchdog/private-DNS mirror), `VpnPreferences`, `PrivateDnsDetector`.
- Extended `Checksums` with `tcpChecksum` (shared pseudo-header code; UDP output
  unchanged) and `DnsResponseSynthesizer.synthesizeError` for SERVFAIL responses.
- Minimal functional dashboard in `MainActivity`: start/stop protection (with the
  system VPN consent flow), boot auto-start switch, Private DNS warning banner,
  captive-portal banner, pause reason and live blocked/allowed/failed counters.

## Modified Files (M4)
- `app/src/main/AndroidManifest.xml` (VPN service, tile, boot receiver; FGS,
  notification, boot permissions)
- `app/src/main/res/values/strings.xml`, `app/src/main/res/drawable/ic_shield.xml`
- `app/src/main/java/com/adshield/app/MainActivity.kt`
- `app/src/main/java/com/adshield/app/dns/Checksums.kt`,
  `app/src/main/java/com/adshield/app/dns/DnsResponseSynthesizer.kt`
- `app/src/main/java/com/adshield/app/vpn/`: `VpnTunConfig.kt`, `VpnStatus.kt`,
  `DnsQueryProcessor.kt`, `DnsTunEngine.kt`, `IpTcpResponseBuilder.kt`,
  `DnsTcpSessionManager.kt`, `ProtectingSocketFactory.kt`, `PrivateDnsDetector.kt`,
  `VpnPreferences.kt`, `AdShieldVpnService.kt`, `AdShieldTileService.kt`,
  `VpnBootReceiver.kt`
- Tests in `app/src/test/java/com/adshield/app/vpn/`: `VpnTestData.kt`,
  `VpnTunConfigTest.kt`, `VpnStatusHolderTest.kt`, `DnsQueryProcessorTest.kt`,
  `IpTcpResponseBuilderTest.kt`, `DnsTcpSessionManagerTest.kt`, `DnsTunEngineTest.kt`,
  `ProtectingSocketFactoryTest.kt`

Earlier milestones (unchanged this beat) live in `filter/`, `dns/`, `upstream/` and
their test packages.

## Verification Summary
`./scripts/verify.sh` → PASS:
- Static anti-brick/privacy invariants: no full-tunnel routes, VpnService present with
  `addDisallowedApplication`, no unscoped accessibility service.
- `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk`.
- `testDebugUnitTest`: 173 tests, 0 failures, 0 errors.
  - New M4 suite (55): DnsTcpSessionManagerTest 14, DnsQueryProcessorTest 12,
    DnsTunEngineTest 7, IpTcpResponseBuilderTest 7, VpnStatusHolderTest 7,
    VpnTunConfigTest 6, ProtectingSocketFactoryTest 2.
  - Existing suites (118): filter 23, DNS wire 50, upstream 45.

## Next Action
M5: Jetpack Compose UI (Dashboard, YouTube, Logs, Apps, Lists tabs), query log with
one-tap allow/block, per-app bypass list wired to `VpnPreferences.bypassPackages`,
and the WorkManager filter updater with atomic swap. Then gate with
`./scripts/verify.sh`.

## Lessons Learned
- Fail-open has to tear the TUN down, not merely bypass the filter. Bypassing only
  helps when the upstream still works (captive portals); with a dead upstream the
  only way to restore internet is to let the system DNS take over by closing the
  interface.
- Self-exclusion also solves the DoH bootstrap loop: OkHttp resolves
  `cloudflare-dns.com` etc. as part of our own (disallowed) app, so it never
  re-enters our TUN.
- Private DNS must be detected on non-VPN networks. While the VPN is up, the
  default network's `LinkProperties` belong to the VPN, so scan all networks and
  skip `TRANSPORT_VPN` before checking `isPrivateDnsActive`.
- Android 14+ foreground services need a type: a VPN uses `systemExempted` with
  `FOREGROUND_SERVICE_SYSTEM_EXEMPTED`; the three-arg `startForeground` is guarded
  to API 34+.
- DNS-over-TCP needs real session state: ISN reuse on SYN retransmission,
  trimming of retransmitted bytes, re-ACK of future segments, and MTU-sized
  segmentation of large answers (the TUN drops oversized packets).
- A TUN reader that dies while protection is on blackholes DNS: its `finally`
  must fail open.
- `VpnAddress` validates its prefix via a computed getter so the check works
  during `init` regardless of declaration order.
- `./scripts/verify.sh` greps source text for `VpnService`; the M4 service now
  satisfies the self-exclusion invariant for real.
