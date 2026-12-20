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
