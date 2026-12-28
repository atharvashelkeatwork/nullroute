# SPEC.md — AdShield System-Wide Android Ad Blocker + YouTube Companion

## Tech Stack
- Kotlin 2.x, Gradle Kotlin DSL, Android SDK 35 (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)
- Jetpack Compose + Material 3 (Navigation Bar with tabs: Dashboard, YouTube, Logs, Apps, Lists)
- Coroutines + Flow, Room (query logs & custom rules), OkHttp (DoH + filter list sync), WorkManager (scheduled filter updates)
- JUnit 4/5 + MockK + Robolectric for JVM unit tests (must run headless without an emulator)

## Milestones

### M1: Project Scaffold & Core Domain Engine
- Valid Gradle Android project (`app` module) compiling cleanly with `assembleDebug` and `testDebugUnitTest`.
- `DomainFilterEngine`:
  - Fast Trie / suffix matcher supporting hosts format (`0.0.0.0 ad.example.com`) and AdGuard domain rules (`||ad.example.com^`, `@@||safe.example.com^`).
  - Precedence: `ImmutableSafeAllowlist` > `UserAllowlist` > `UserBlocklist` > `Blocklists`.
  - Bundled `assets/default_blocklist.txt` (real ad/tracker domains) and `assets/safe_allowlist.txt` (captive portal endpoints like `connectivitycheck.gstatic.com`, `clients3.google.com`, OS/banking/UPI essentials).
- Unit tests proving subdomain blocking, allowlist override, and safe-allowlist immutability.

### M2: Pure-Kotlin DNS Packet Parser & Synthesizer
- Parse raw IPv4 + IPv6 UDP (and TCP fallback) DNS packets from TUN buffers with zero native/NDK dependencies.
- Extract QNAME, QTYPE (A, AAAA, HTTPS/SVCB, CNAME), transaction ID, and flags.
- Synthesize instant blocked responses (`0.0.0.0` for A, `::` for AAAA, or configurable `NXDOMAIN`, TTL 60s) with valid IPv4 header checksum and IPv4/IPv6 UDP pseudo-header checksums.
- Unit tests with real constructed DNS wire packets (A, AAAA, compressed labels, truncated/malformed packets drop safely without crashing).

### M3: Upstream Resolver & Anti-Brick Watchdog
- `UpstreamDnsClient`:
  - Primary: DNS-over-HTTPS (RFC 8484 wire format via OkHttp) with presets (Cloudflare `1.1.1.1`, Quad9 `9.9.9.9`, Google `8.8.8.8`).
  - Automatic fallback to secondary DoH and socket-protected UDP on timeout (>2500ms) or HTTP error.
  - LRU response cache respecting upstream TTL (clamped 30s–300s).
- `ConnectivityWatchdog`:
  - Tracks consecutive upstream failures (excluding blocked domains).
  - After 5 consecutive failures, triggers fail-open fallback / notifies UI instead of deadlocking internet.
  - Captive portal listener (`NET_CAPABILITY_CAPTIVE_PORTAL`) auto-pauses filtering until validated.
- Unit tests simulating timeouts, outages, captive portal transitions, and cache hits.

### M4: DNS-Only `VpnService` & Network Lifecycle
- `AdShieldVpnService` extending `VpnService`:
  - Foreground service with persistent low-priority notification + Pause/Resume action.
  - Strictly DNS-only TUN (`10.111.222.1/32` & `fd00:111:222::1/128`; local addresses `10.111.222.2/32` & `fd00:111:222::2/128`).
  - Calls `addDisallowedApplication(packageName)` for self + all user-bypassed apps.
  - Cleanly handles Wi-Fi <-> cellular handoffs without leaking threads or dropping packets.
  - Opt-in auto-start on boot (`RECEIVE_BOOT_COMPLETED`) and Quick Settings `TileService`.

### M5: Jetpack Compose UI, Per-App Bypass & Filter Updater
- **Dashboard:** Big protection toggle, Private DNS warning banner (if active), Captive Portal paused banner, live blocked/allowed counters, upstream DoH preset selector, YouTube Auto-Skip status card.
- **Query Log:** Real-time searchable DNS feed (blocked/allowed) with 1-tap Allow/Block per domain.
- **Apps (Per-App Bypass):** Searchable installed apps list with toggle to exclude banking/UPI/work apps from the VPN.
- **Filter Lists:** Toggle remote lists (e.g., StevenBlack, OISD, Hagezi) + WorkManager 24h update with atomic swap so a broken download never clears active filters.

### M6: YouTube Companion (Official Auto-Skip/Mute + Built-in Ad-Free Tab)
- **Mode A — Official YouTube Auto-Skip & Auto-Mute:**
  - `YouTubeAdSkipAccessibilityService` declared in `AndroidManifest.xml` with `res/xml/youtube_ad_skip_service_config.xml` strictly restricting `android:packageNames="com.google.android.youtube"`.
  - Pure-Kotlin testable state machine `YouTubeAdSkipController`:
    - Matches skip button nodes (known YouTube skip button IDs like `skip_ad_button`, `skip_ad_button_text` and text/contentDescription matching `"Skip"`, `"Skip ad"`, `"Skip ads"`) and fires `ACTION_CLICK` with >= 750ms debounce.
    - Detects active ad playback markers (`ad_progress_text`, `ad_badge`, `"Sponsored"`, ad countdown labels), saves current `AudioManager.STREAM_MUSIC` volume once, mutes audio while ad is active, and restores exact previous volume when ad disappears or user leaves YouTube.
    - Respects user opt-in toggles (Auto-Skip ON/OFF, Auto-Mute ON/OFF) stored in DataStore/SharedPreferences; Dashboard includes a 1-tap shortcut to Android Accessibility Settings.
- **Mode B — Built-in Ad-Free YouTube Tab (`AdFreeYouTubeScreen`):**
  - Dedicated `YouTube` tab in the app's bottom navigation bar loading `https://m.youtube.com` inside a hardened Android `WebView`.
  - `YouTubeUrlFilter` wired into `WebViewClient.shouldInterceptRequest` to return empty `204` responses for ad/tracker requests (`doubleclick.net`, `googlesyndication.com`, `googleadservices.com`, `/pagead/`, `/api/stats/ads`, `/ptracking`, `/get_midroll_info`, etc.) plus `DomainFilterEngine` checks—while never blocking `googlevideo.com` video streams or core YouTube player scripts.
  - Injected CSS + lightweight `MutationObserver` JS script hiding promoted cards/ad shelves (`ytm-promoted-sparkles-web-renderer`, `ytm-companion-ad-renderer`, `.ad-interrupting`), auto-clicking web skip buttons, and fast-forwarding inline ad video overlays safely.
  - Fullscreen video support (`WebChromeClient.onShowCustomView` / `onHideCustomView`), top navigation bar (Back, Forward, Reload, Home), and a Clear WebView Data button.
- Unit tests for both `YouTubeAdSkipController` (mute/restore/debounce/edge cases) and `YouTubeUrlFilter` (blocks ad URLs, allows core playback URLs).
- Final verification via `./scripts/verify.sh --final`.

### M7: High-Coverage Blocking, Bug-Free YouTube Fullscreen & UI/UX Overhaul
- **Blocking Power & DNS Completeness (Fixes ~50% eXtreme Test leak):**
  - Update `DomainFilterEngine` parser to handle ALL standard blocklist formats cleanly and memory-efficiently (streaming line-by-line):
    1. Hosts format (`0.0.0.0 ad.example.com`, `127.0.0.1 ad.example.com`)
    2. AdGuard/ABP domain format (`||ad.example.com^`, `@@||safe.example.com^`)
    3. Plain domain lists (one domain per line, e.g., HaGeZi `pro.txt` and OISD `domainswild2`, ignoring `#` / `!` comments and stripping leading `*.` or `.`).
  - Configure default enabled remote filter lists with real, high-coverage URLs:
    - **HaGeZi Multi PRO** (`https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/pro-onlydomains.txt`) — enabled by default
    - **OISD Big** (`https://big.oisd.nl/domainswild2`) — enabled by default
    - **StevenBlack Unified** (`https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts`) — optional
    - **AdGuard DNS Filter** (`https://adguardteam.github.io/HostlistsRegistry/assets/filter_1.txt`) — optional
  - Auto-trigger an initial filter list download on first app launch / first VPN start if only the bundled fallback list is present, show a clear loading/sync progress bar + exact active rule count (e.g. `184,230 rules active`), and persist downloaded lists to internal storage so they reload instantly on restart.
  - Ensure DNS synthesizer handles `QTYPE` `A (1)`, `AAAA (28)`, `CNAME (5)`, `SVCB (64)`, and `HTTPS (65)` for blocked domains (returning `0.0.0.0` for A, `::` for AAAA, and `NODATA`/`NXDOMAIN` with TTL 60s for HTTPS/SVCB/other types so Chrome never stalls or falls back).
  - Add a dismissible tip on the Dashboard warning users to disable **Chrome → Settings → Privacy and security → Use secure DNS** so Chrome doesn't bypass local VPN DNS.
- **YouTube Tab (`AdFreeYouTubeScreen`) Bug Fixes & Native-Like UX:**
  - Add `android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden"` to `MainActivity` in `AndroidManifest.xml` so rotating to landscape NEVER destroys the Activity or resets video playback.
  - Retain a single `WebView` instance across recompositions and tab switches (do not reload `m.youtube.com` when switching between Dashboard and YouTube tabs).
  - Fix fullscreen playback (`WebChromeClient.onShowCustomView` / `onHideCustomView`):
    - Render the fullscreen custom view in a dedicated full-screen overlay above the Scaffold, hiding the bottom navigation bar and top toolbar.
    - Hide system status/navigation bars via `WindowInsetsControllerCompat` (sticky immersive mode) and request `ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE` while fullscreen, restoring `SCREEN_ORIENTATION_UNSPECIFIED` and system bars on exit.
    - Intercept system Back press via `BackHandler`: exit fullscreen first, else `webView.goBack()`, else normal back navigation.
  - Enable `domStorageEnabled = true`, `javaScriptEnabled = true`, `mediaPlaybackRequiresUserGesture = false`, third-party cookie support (so login persists), and hardware acceleration.
  - Make the top YouTube control bar ultra-compact (slim single row: Back, Reload, Home, Clear Data, subtle progress bar) so maximum vertical screen space goes to YouTube.
- **App-Wide Material 3 UI/UX Polish:**
  - Clean, modern dark-first Material 3 theme (`enableEdgeToEdge()` with proper `Scaffold` + `statusBarsPadding()` / `navigationBarsPadding()` so nothing overlaps the camera cutout or gesture bar).
  - **Dashboard:** Centered hero shield power button with clear ON/OFF/PAUSED visual state, compact 3-stat row (Blocked, Allowed, Active Rules), sleek upstream DNS selector chips, and compact expandable status cards for Private DNS / Chrome Secure DNS / YouTube Auto-Skip.
  - **Logs, Apps & Lists tabs:** Crisp cards, fast search bars, clear empty states, pull/button refresh with spinner + last-updated timestamp, and zero janky scrolling.
- Add JVM unit tests verifying: (1) plain-domain + wildcard + AdGuard + hosts parsing, (2) blocked DNS synthesis for `HTTPS (65)` and `SVCB (64)` queries, and (3) `MainActivity` manifest `configChanges` intact.

### M8: Strip All YouTube Features & Maximize UPI/Banking Compatibility
- **Remove Accessibility Auto-Skipper completely:**
  - Remove `<service android:name=".youtube.YouTubeAdSkipAccessibilityService" ...>` from `AndroidManifest.xml`.
  - Delete `app/src/main/res/xml/youtube_ad_skip_service_config.xml` and `accessibility_service_description` from `strings.xml`.
  - Delete the entire `app/src/main/java/com/adshield/app/youtube/` package and `app/src/test/java/com/adshield/app/youtube/` test package.
- **Remove Built-in YouTube WebView Tab completely:**
  - Delete `app/src/main/java/com/adshield/app/ui/AdFreeYouTubeScreen.kt` (and any related WebView helpers/tests).
  - Remove the `YouTube` tab from the bottom navigation bar so the app has 4 clean tabs: **Dashboard, Logs, Apps, Lists**.
  - Remove the "YouTube Auto-Skip" status card and any YouTube-related preferences/UI state from the Dashboard and ViewModel/Repository.
- **Default UPI & Banking Auto-Bypass:**
  - On first launch (or migration if not yet applied), pre-add common Indian UPI & banking packages to the Per-App Bypass list if installed (still fully user-toggleable in the **Apps** tab):
    - `com.google.android.apps.nbu.paisa.user` (GPay)
    - `com.phonepe.app` (PhonePe)
    - `net.one97.paytm` (Paytm)
    - `in.org.npci.upiapp` (BHIM)
    - `com.dreamplug.androidapp` (CRED)
    - `com.hdfcbank.android.now` (HDFC Bank)
    - `org.npci.token.hdfc` (HDFC Digital Rupee)
    - `com.csam.icici.bank.imobile` (iMobile Pay)
    - `com.sbi.lotusintouch` (YONO SBI)
    - `com.axis.mobile` (Axis Mobile)
- **Verification:**
  - Keep all DNS VPN blocking (M1–M5 + M7 500k+ rule engine & Material 3 UI) intact and add/update JVM unit tests covering the default UPI/banking bypass seeding.
  - Ensure `./scripts/verify.sh --final` passes with zero AccessibilityService or YouTube references remaining.

### M9: Full `nullroute` Rebrand, Concept 2 Logo & OpenCode × Google UX Overhaul
- **Branding & Identity:**
  - Set `rootProject.name = "nullroute"` in `settings.gradle.kts` and `applicationId = "io.github.atharvashelkeatwork.nullroute"` in `app/build.gradle.kts`.
  - Update all user-visible strings, launcher label, notification channel, and Quick Settings tile to `nullroute`.
  - Implement Concept 2 (`n·` Broken Route Monogram) per `DESIGN.md`: `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher.xml`, `mipmap-anydpi-v26/ic_launcher_round.xml`, and `ic_nullroute.xml`.
  - Wire `@mipmap/ic_launcher`, `@mipmap/ic_launcher_round`, and `@drawable/ic_nullroute` in `AndroidManifest.xml`.
- **OpenCode Theme System (Follow System + 1-Tap Override):**
  - Bundle `JetBrains Mono` Regular/Medium/Bold TTF files in `app/src/main/res/font/`.
  - Implement `NullRouteTheme` supporting `ThemeMode.SYSTEM` (default), `ThemeMode.DARK` (Dark TUI), and `ThemeMode.LIGHT` (Light Paper) persisted in preferences, with a 1-tap switcher pill in the Dashboard top bar.
  - Apply `fontFeatureSettings = "tnum"` to all counters/timestamps, sharp `4.dp`/`6.dp` radii, and flat `1.dp` hairline borders.
- **Google-Grade UX Tempo & Zero-Jank Optimization:**
  - Integrate `androidx.core:core-splashscreen` for instant zero-flash startup.
  - Implement async `AppIconCache` (`LruCache<String, ImageBitmap>` on `Dispatchers.IO`) for 120fps scrolling on the **Apps** tab.
  - Add optimistic UI updates + tactile Android haptics on master toggle, upstream selector, theme pill, per-app bypass, and log actions.
  - Upgrade **Logs** tab with instant filter chips (`ALL`, `BLOCKED`, `ALLOWED`), 150ms debounced search, stable keys/`contentType`, and 1-tap Allow/Block with **Undo** Snackbar.
  - Add/update JVM unit tests for `ThemeMode` persistence/cycling, `AppIconCache`, and log filtering.

### M10: GitHub Release Readiness (`README.md`, `LICENSE` & Final Polish)
- Write a crisp, professional `README.md` at the repo root covering:
  - `nullroute` overview (`0.0.0.0 · Non-root system-wide Android DNS sinkhole`).
  - ASCII architecture diagram showing DNS-only TUN routing (`10.111.222.1/32` & `fd00:111:222::1/128`).
  - Anti-brick & UPI/banking safety guarantees (self-exclusion, 2.5s fail-open watchdog, captive portal auto-pause, zero AccessibilityService, default UPI/banking bypass, immutable safe-allowlist).
  - Features, setup tips (Private DNS, Chrome Secure DNS, honest note on first-party YouTube/social feed ads), and build/install commands.
- Add an `MIT` `LICENSE` file (Copyright 2026 Atharva Shelke).
- Verify repo cleanliness and pass `./scripts/verify.sh --final`.

### M11: Silent Foreground VPN (Zero Notification Shade Clutter) & Adaptive Icon Enforcement
- Remove `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` from `AndroidManifest.xml` and remove all runtime `POST_NOTIFICATIONS` permission requests/dialogs from `MainActivity` or UI screens.
- Keep `startForeground(...)` intact inside `AdShieldVpnService` (required by Android OS so the VPN stays alive), and configure its notification channel to `NotificationManager.IMPORTANCE_MIN`, `setShowBadge(false)`, and `lockscreenVisibility = Notification.VISIBILITY_SECRET` so Android 13–15 hides the shade card completely (showing only Android's system VPN key) while Android 8–12 stays silent and collapsed.
- Preserve the verified `36x36` adaptive icon layers (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher*.xml`) and ensure `AndroidManifest.xml` uses `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round` with no conflicting legacy PNG launcher icons in `res/mipmap-*`.
- Update `README.md` if it mentions notification prompts, and pass `./scripts/verify.sh --final`.

### M12: Complete `io.github.atharvashelkeatwork.nullroute` Codebase Refactor & APK Naming
- **Package & Namespace Refactor (Zero `adshield` leftovers):**
  - Update `namespace = "io.github.atharvashelkeatwork.nullroute"` (matching `applicationId`) in `app/build.gradle.kts`.
  - Move all Kotlin sources and tests from `app/src/main/java/com/adshield/app/` and `app/src/test/java/com/adshield/app/` to `app/src/main/java/io/github/atharvashelkeatwork/nullroute/` and `app/src/test/java/io/github/atharvashelkeatwork/nullroute/`, removing the empty `com/adshield/` directory tree completely.
  - Update every `package` declaration, `import`, and `AndroidManifest.xml` component reference to `io.github.atharvashelkeatwork.nullroute`.
- **Class & Symbol Cleanup:**
  - Rename `AdShieldVpnService` → `NullRouteVpnService`, `AdShieldTileService` → `NullRouteTileService`, and any other `AdShield*` / `adshield` classes, test files, log tags, SharedPreferences names, Room DB names, notification channel IDs, or comments to `NullRoute*` / `nullroute`.
  - Update `README.md` to reference `NullRouteVpnService`, `nullroute-debug.apk`, and the `io.github.atharvashelkeatwork.nullroute` package structure.
- **Output APK Naming:**
  - Set `base { archivesName.set("nullroute") }` in `app/build.gradle.kts` so debug builds output `app/build/outputs/apk/debug/nullroute-debug.apk` (and release builds output `nullroute-release.apk`).
  - Run `./gradlew clean` before building so no stale `app-debug.apk` remains in `app/build/outputs/apk/debug/`.
- **Verification:**
  - Zero occurrences of `adshield` (case-insensitive) anywhere in `app/src/` or `app/build.gradle.kts`.
  - Pass `./scripts/verify.sh --final` and write a detailed multi-line Conventional Commit message to `.loop-commit-msg`.
