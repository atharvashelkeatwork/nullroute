# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: M6 (complete)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6]
LAST_VERIFICATION: PASS (./scripts/verify.sh --final, 258 JVM tests, 0 failures, debug APK built)

## Completed This Beat (M6)
- **Mode A - official YouTube app automation:**
  - `YouTubeAdSkipAccessibilityService` declared in `AndroidManifest.xml` with the
    YouTube-scoped `res/xml/youtube_ad_skip_service_config.xml`
    (`android:packageNames="com.google.android.youtube"`); the code re-checks the
    package before touching the tree as defence in depth.
  - Pure-Kotlin `YouTubeAdSkipController` state machine: skip matching by known
    view ids (`skip_ad_button`, `skip_ad_button_text`, ...) and text/content
    description (`Skip`, `Skip ad`, `Skip ads`), >=750ms debounce, ad-playback
    detection (`ad_progress_text`, `ad_badge`, ad countdowns, "Sponsored" only
    with player context), save-once/mute and exact restore of
    `AudioManager.STREAM_MUSIC`, restore on ad end, auto-mute opt-out or leaving
    YouTube, and per-event opt-in checks.
  - `YouTubePreferences` (SharedPreferences) keeps the Auto-Skip / Auto-Mute
    toggles shared by the service, YouTube tab and Dashboard.
- **Mode B - built-in ad-free YouTube tab:**
  - `AdFreeYouTubeScreen`: hardened `WebView` on `https://m.youtube.com` with a
    top bar (Back, Forward, Reload, Home, Clear data), fullscreen playback via
    `WebChromeClient.onShowCustomView`/`onHideCustomView`, and 204 interception
    in `WebViewClient.shouldInterceptRequest`.
  - `YouTubeUrlFilter`: blocks ad/tracker hosts (`doubleclick.net`,
    `googlesyndication.com`, `googleadservices.com`, ...) and ad paths
    (`/pagead/`, `/api/stats/ads`, `/ptracking`, `/get_midroll_info`, ...), also
    consults `DomainFilterEngine`, and never blocks `googlevideo.com` playback
    or core YouTube player scripts.
  - `YouTubeWebScripts`: injected CSS hides promoted cards/shelves/overlays and
    a throttled `MutationObserver` clicks web skip buttons and fast-forwards
    inline ad video only while an ad is reported.
  - The YouTube tab now shows the companion controls as a collapsible card above
    the ad-free player.

## Modified Files (M6)
- `app/src/main/AndroidManifest.xml` (accessibility service declaration)
- `app/src/main/java/com/adshield/app/ui/YouTubeScreen.kt` (companion card + player)
- New `app/src/main/java/com/adshield/app/ui/AdFreeYouTubeScreen.kt`
- New `app/src/main/java/com/adshield/app/youtube/`: `YouTubeAdSkipController.kt`,
  `YouTubeAdNodeMatcher.kt`, `YouTubeAdSkipAccessibilityService.kt`,
  `YouTubeUrlFilter.kt`, `YouTubeWebScripts.kt`
- Tests: `youtube/YouTubeAdSkipControllerTest.kt` (19),
  `youtube/YouTubeUrlFilterTest.kt` (11), `youtube/YouTubeWebScriptsTest.kt` (4)

Earlier milestones (unchanged this beat) live in `filter/`, `dns/`, `upstream/`,
`vpn/`, `ui/` and their test packages.

## Verification Summary
`./scripts/verify.sh --final` → PASS:
- Static anti-brick/privacy invariants: no full-tunnel routes, VpnService with
  self-exclusion, accessibility config scoped to `com.google.android.youtube`.
- `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk`.
- `testDebugUnitTest`: 258 tests, 0 failures, 0 errors.
  - New M6 suites (34): YouTubeAdSkipController 19, YouTubeUrlFilter 11,
    YouTubeWebScripts 4.
  - Existing suites (224): filter 23, DNS wire 50, upstream 45, VPN 55,
    plus the M5 UI-domain suites (QueryLogStore, UserRuleSet, FilterListStore,
    FilterListUpdater, RuleSetAssembler, AppListFilter, AccessibilityServiceMatcher).
- Final component check found all required classes: `AdShieldVpnService`,
  `DomainFilterEngine`, `UpstreamDnsClient`, `ConnectivityWatchdog`,
  `YouTubeAdSkipAccessibilityService`, `YouTubeAdSkipController`,
  `AdFreeYouTubeScreen`, `YouTubeUrlFilter`.

## Next Action
None - M1 through M6 are complete and the final verification passes.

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
- The accessibility tree is flattened into a plain `List<YouTubeUiNode>` before
  the controller runs: this keeps debounce/mute logic 100% JVM-testable and lets
  the Android service stay a thin adapter (bounded BFS of 400 nodes).
- "Sponsored" alone also labels home-feed cards, so it only counts as ad
  playback together with a skip button or a strong player marker; otherwise
  auto-mute would mute while browsing.
- The WebView URL filter fails open on unparseable/relative URLs and checks
  playback hosts before the blocklist/engine, so a remote list can never kill
  video delivery inside the tab.
- `java.net.URI` gives a cheap pure-JVM URL parse for the filter tests; WebView
  request URLs are always absolute, so relative requests simply fall through.
