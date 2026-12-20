# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M6
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5]
LAST_VERIFICATION: PASS (./scripts/verify.sh, 224 JVM tests, 0 failures, debug APK built)

## Completed This Beat (M5)
- **Tabbed Compose UI** (`ui/`): Material 3 bottom navigation with Dashboard, YouTube,
  Logs, Apps and Lists tabs.
  - Dashboard: big protection toggle, Private DNS warning, captive-portal/paused
    banners, live blocked/allowed/failed counters, DoH preset chips, YouTube
    companion status card and boot auto-start switch.
  - Logs: live searchable DNS feed (All/Blocked/Allowed/Failed chips) with one-tap
    Allow/Block per domain, user-rule badge and Clear.
  - Apps: searchable launcher-app list with per-app bypass switches.
  - Lists: remote-list toggles, last-update/rule-count metadata, manual update.
  - YouTube: auto-skip/auto-mute opt-ins plus accessibility-service status and a
    shortcut to Android accessibility settings.
- **Query log** (`log/`): bounded (500) thread-safe `QueryLogStore` exposed as a
  `StateFlow`; the VPN service records every Blocked/Allowed/Failed outcome with
  domain, reason/upstream source and timestamp.
- **User rules** (`filter/`): `UserRuleSet` moves a domain between allow and block
  on every decision; persisted by `UserRulesRepository` (SharedPreferences).
- **Remote filter lists**: `FilterListCatalog` (StevenBlack, OISD, Hagezi Pro),
  atomic `FilterListStore` (write + fsync + `Files.move(ATOMIC_MOVE)`), validated
  downloads (`FilterListUpdater`), OkHttp-backed `FilterListManager`, WorkManager
  `FilterUpdateWorker` scheduled every 24h with a network constraint.
- **Rule assembly**: `RuleSetAssembler` + `FilterRuleProvider` feed bundled assets,
  enabled downloaded lists and user allow/block rules into the VPN's
  `DomainFilterEngine`.
- **Live reconfiguration**: `AdShieldVpnService.ACTION_RESTART` tears the pipeline
  down and re-initializes it, so DoH preset, bypass, list and user-rule changes
  apply immediately; per-app bypass changes also restart the TUN.
- Added `androidx.work:work-runtime-ktx` and Compose `material-icons-core`, plus the
  launcher `<queries>` manifest element for the Apps tab.

## Modified Files (M5)
- `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`,
  `app/src/main/res/values/strings.xml`
- `app/src/main/java/com/adshield/app/MainActivity.kt`
- `app/src/main/java/com/adshield/app/vpn/AdShieldVpnService.kt`
- New `app/src/main/java/com/adshield/app/ui/`: `Theme.kt`, `AppTab.kt`,
  `Components.kt`, `AdShieldApp.kt`, `DashboardScreen.kt`, `LogsScreen.kt`,
  `AppsScreen.kt`, `ListsScreen.kt`, `YouTubeScreen.kt`
- New `app/src/main/java/com/adshield/app/log/QueryLog.kt`
- New `app/src/main/java/com/adshield/app/apps/InstalledApps.kt`
- New `app/src/main/java/com/adshield/app/youtube/`: `YouTubePreferences.kt`,
  `AccessibilityServiceState.kt`
- New `app/src/main/java/com/adshield/app/filter/`: `UserRuleSet.kt`,
  `UserRulesRepository.kt`, `FilterListCatalog.kt`, `FilterListStore.kt`,
  `FilterListPreferences.kt`, `FilterListUpdater.kt`, `FilterListManager.kt`,
  `FilterUpdateWorker.kt`, `FilterUpdateScheduler.kt`, `RuleSetAssembler.kt`,
  `FilterRuleProvider.kt`
- New `app/src/main/res/xml/youtube_ad_skip_service_config.xml` (YouTube-scoped
  accessibility config, referenced by the M6 service)
- Tests: `log/QueryLogStoreTest.kt` (9), `filter/UserRuleSetTest.kt` (9),
  `filter/RuleSetAssemblerTest.kt` (6), `filter/FilterListStoreTest.kt` (9),
  `filter/FilterListUpdaterTest.kt` (7), `apps/AppListFilterTest.kt` (5),
  `youtube/AccessibilityServiceMatcherTest.kt` (6)

Earlier milestones (unchanged this beat) live in `filter/`, `dns/`, `upstream/`,
`vpn/` and their test packages.

## Verification Summary
`./scripts/verify.sh` → PASS:
- Static anti-brick/privacy invariants: no full-tunnel routes, VpnService with
  self-exclusion, accessibility config scoped to `com.google.android.youtube`.
- `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk`.
- `testDebugUnitTest`: 224 tests, 0 failures, 0 errors.
  - New M5 suites (51): QueryLogStore 9, UserRuleSet 9, FilterListStore 9,
    FilterListUpdater 7, RuleSetAssembler 6, AppListFilter 5,
    AccessibilityServiceMatcher 6.
  - Existing suites (173): filter 23, DNS wire 50, upstream 45, VPN 55.

## Next Action
M6: YouTube Companion.
- Mode A: `YouTubeAdSkipAccessibilityService` + manifest/XML scoping, pure-Kotlin
  `YouTubeAdSkipController` (skip-node matching with ≥750ms debounce, ad markers,
  save-once/mute/restore volume, user opt-in toggles).
- Mode B: `AdFreeYouTubeScreen` WebView tab (`https://m.youtube.com`),
  `YouTubeUrlFilter` for ad/tracker requests (never `googlevideo.com` or player
  scripts), injected CSS/MutationObserver, fullscreen support, top nav bar and
  Clear WebView Data.
- Unit tests for controller and URL filter, then `./scripts/verify.sh --final`.

## Lessons Learned
- Room was intentionally not added: the query log is a bounded in-memory
  `StateFlow` and user rules persist in SharedPreferences. This keeps every
  decision path JVM-testable without KSP/Robolectric while still surviving app
  restarts for user rules. WorkManager (explicitly required for 24h updates) was
  added.
- `DomainFilterEngine` is an immutable snapshot built when the TUN is established.
  Any rule, list, bypass or DoH change therefore needs a pipeline restart;
  `ACTION_RESTART` also resets `initialised` so a paused session picks up new rules
  on resume.
- Atomic list swap: write to `.tmp`, fsync, then `Files.move(ATOMIC_MOVE)`. An
  invalid or half-downloaded list is rejected before the move, so active filters
  are never cleared by a broken download.
- Background WorkManager updates cannot restart a foreground service on modern
  Android; newly downloaded lists apply on the next VPN start (manual updates from
  the Lists tab restart immediately).
- `verify.sh` greps source text for `AccessibilityService`, which matches helper
  class names too; the YouTube-scoped `res/xml` config is already in place so the
  invariant check stays meaningful.
- SharedPreferences `StringSet` values are mutable aliases: copy on read and on
  write (`toSet()`), otherwise UI and service can observe each other's edits.
- The query log and VPN status are process-wide singletons; the VPN service and
  the Compose UI share them, so no binding or IPC is needed for the live feed.
