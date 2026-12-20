# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: M7 (complete)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7]
LAST_VERIFICATION: PASS (./scripts/verify.sh --final)

## Next Action
None. All milestones M1–M7 are implemented and the final verification passes.

## Completed in M7
- Blocklist parsing is streaming and covers hosts, AdGuard/ABP, plain-domain lists and
  `*.`/leading-dot wildcards; tries are built directly from text with lazy child maps.
- Default lists are HaGeZi Multi PRO + OISD Big (enabled by default); StevenBlack and
  AdGuard DNS Filter stay optional. First launch/VPN start auto-syncs missing lists and
  the Dashboard/Lists show sync progress plus the active rule count.
- Blocked HTTPS(65)/SVCB(64)/CNAME/other queries return NODATA (or NXDOMAIN) with a TTL-60
  SOA for negative caching; A/AAAA still return 0.0.0.0 / ::.
- Dashboard: hero shield ON/OFF/PAUSED control, Blocked/Allowed/Active-rules stats,
  upstream chips, dismissible Chrome Secure DNS tip and expandable status cards.
- YouTube tab: one retained WebView across tab switches, fullscreen overlay above the
  Scaffold with immersive landscape + Back handling, third-party cookies/login and a slim
  toolbar (Back, Reload, Home, Clear Data, progress bar).
- MainActivity declares `configChanges` for rotation, the app is edge-to-edge with
  safeDrawing insets, and the night theme avoids a white launch flash.

## Modified Files
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/adshield/app/MainActivity.kt`
- `app/src/main/java/com/adshield/app/dns/DnsResponseSynthesizer.kt`
- `app/src/main/java/com/adshield/app/filter/*` (engine, parser, trie, catalog, manager, prefs, store)
- `app/src/main/java/com/adshield/app/ui/*` (YouTube controller, YouTube tab, dashboard, lists, logs, apps, components)
- `app/src/main/java/com/adshield/app/vpn/AdShieldVpnService.kt`, `VpnPreferences.kt`, `VpnStatus.kt`
- `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`
- `scripts/verify.sh` (closed two missing `fi` blocks)
- Tests: `FilterRuleParserTest`, `DomainFilterEngineTest`, `DnsResponseSynthesizerTest`,
  `FilterListCatalogTest`, `MainActivityManifestTest`

## Verification Summary
- `./scripts/verify.sh --final`: PASS (invariants, assembleDebug, testDebugUnitTest, component checks)
- APK: `app/build/outputs/apk/debug/app-debug.apk`

## Lessons Summary
- Large remote lists must stream into the trie; keeping the intermediate string lists alive
  doubles memory for no benefit.
- Negative answers need an SOA record, otherwise browsers keep retrying blocked
  HTTPS/SVCB lookups instead of caching the NODATA response.
- A WebView must be owned above the tab switcher and released only with the Activity, or
  every tab change reloads m.youtube.com.
- `configChanges` on MainActivity keeps rotation from recreating the Activity (and WebView)
  during fullscreen video.

## Lessons Learned
- `canyoublockit.com` eXtreme test leaked ~50% because bundled blocklist was small and HTTPS(65)/SVCB(64) + plain-domain lists need full support.
- `MainActivity` lacked `android:configChanges`, causing rotation in YouTube fullscreen to reset the WebView.
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and `fd00:111:222::1/128`) and Accessibility strictly scoped to `com.google.android.youtube`.
