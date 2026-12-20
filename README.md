# nullroute

`0.0.0.0 · non-root system-wide android dns sinkhole`

nullroute is a lean, non-root DNS sinkhole for Android. It runs a local `VpnService`
(`NullRouteVpnService`) that captures **only DNS traffic**, filters it through a
high-coverage domain engine, and returns instant sinkhole answers for ad, tracker and
telemetry domains. Everything else — banking, UPI payments, video, browsing — never
enters the tunnel.

No root. No AccessibilityService. No HTTPS interception. Just DNS.

## Architecture

```
                      +--------------------------------------------+
Apps / system DNS --> | VpnService TUN (DNS-only)                  |
(UDP + TCP fallback)  | local   10.111.222.2/32                    |
                      |         fd00:111:222::2/128                |
                      | routes  10.111.222.1/32     (dummy DNS)    |
                      |         fd00:111:222::1/128 (dummy DNS)    |
                      +--------------------------------------------+
                                             |
                                             | parse IPv4/IPv6 + DNS
                                             v
                      +--------------------------------------------+
                      | DomainFilterEngine (suffix trie)           |
                      | immutable safe allowlist                   |
                      |   > user allowlist                         |
                      |   > user blocklist                         |
                      |   > remote + bundled blocklists            |
                      +--------------------------------------------+
                BLOCKED |                                 | ALLOWED
                        v                                 v
          +--------------------------+   +---------------------------------+
          | synthesize in-place      |   | DNS-over-HTTPS upstream         |
          | A          -> 0.0.0.0    |   | 1.1.1.1 / 9.9.9.9 / 8.8.8.8     |
          | AAAA       -> ::         |   | 2.5s timeout -> secondary DoH   |
          | HTTPS/SVCB -> NODATA     |   | then socket-protected UDP       |
          | TTL 60s                  |   | LRU cache (TTL 30-300s)         |
          +--------------------------+   +---------------------------------+
                                                          |
                                                          | 5 consecutive failures
                                                          v
                                         +---------------------------------+
                                         | fail-open: stop blackholing     |
                                         | internet, notify the UI         |
                                         +---------------------------------+
```

Only two host routes are ever installed on the TUN interface. No `0.0.0.0/0`,
no `::/0` — the default route stays with the real network, which is what keeps
the device online even if the DNS path breaks.

## Anti-brick & UPI/banking safety guarantees

- **DNS-only routing** — the VPN installs host routes to the dummy resolvers only
  (`10.111.222.1/32`, `fd00:111:222::1/128`). All other traffic bypasses the tunnel.
- **Self-exclusion & socket protection** — the app always calls
  `addDisallowedApplication(packageName)` for itself (plus every user-bypassed app)
  and `protect(socket)` on upstream sockets, so its own DoH traffic can't loop back.
- **Fail-open watchdog** — upstream timeout is capped at **2.5 s**, queries fall back
  to a secondary DoH resolver, and after **5 consecutive failures** (blocked domains
  excluded) the VPN fails open instead of deadlocking the internet.
- **Captive-portal guard** — filtering auto-pauses when Android reports
  `NET_CAPABILITY_CAPTIVE_PORTAL` and resumes once the network is validated, so
  hotel/airport logins always work.
- **Immutable safe allowlist** — `assets/safe_allowlist.txt` (connectivity checks,
  Play services, Google auth, DNS bootstrap, banking/UPI endpoints) can never be
  overridden by a user rule or a remote blocklist.
- **Default UPI/banking bypass** — GPay, PhonePe, Paytm, BHIM, CRED, HDFC, iMobile,
  YONO SBI and Axis Mobile are pre-added to the per-app bypass list when installed
  (still user-toggleable).
- **Zero AccessibilityService** — nothing can read or click inside other apps'
  screens; Play Protect / UPI trust is preserved by design.

## Features

- **DNS engine** — streaming parser for hosts format, AdGuard/ABP domain rules
  (`||example.com^`, `@@||safe.example.com^`) and plain domain lists; suffix-trie
  matching with subdomain coverage and strict precedence.
- **High-coverage lists** — bundled fallback blocklist plus remote
  [HaGeZi Multi PRO](https://github.com/hagezi/dns-blocklists) and
  [OISD Big](https://oisd.nl) enabled by default (StevenBlack Unified and the
  AdGuard DNS filter are optional). WorkManager refreshes every 24 h with an
  atomic swap, so a broken download never clears active rules.
- **DoH upstreams** — Cloudflare, Quad9 or Google, secondary fallback, and an
  LRU response cache honouring upstream TTLs (clamped 30–300 s).
- **Query log** — live blocked/allowed feed with instant filter chips,
  150 ms debounced search, and 1-tap Allow/Block with Undo.
- **Per-app bypass** — searchable installed-app list; exclude any app from the VPN.
- **Dashboard** — one-tap protection hero, live `BLOCKED · ALLOWED · RULES`
  counters, upstream selector, Private DNS health row, Chrome Secure DNS tip,
  boot-start toggle.
- **Quick Settings tile & boot start** (both opt-in), plus a silent foreground-service
  notification: no notification permission is requested, so Android 13+ shows only
  the system VPN key instead of a shade card.
- **Design** — Material 3 in JetBrains Mono with tabular numerals, Dark TUI and
  Light Paper palettes (follow system, 1-tap override), splash screen, haptics,
  and a 4-tab terminal layout: `status · logs · apps · lists`.

Requires **Android 8.0 (API 26)** or newer; targets API 35.

## Setup tips

- **Private DNS:** if Android's Private DNS is active, the system resolver may
  bypass the VPN. Set it to *Automatic* (or Off) while nullroute is running —
  the dashboard shows a warning when it detects this.
- **Chrome Secure DNS:** disable *Chrome → Settings → Privacy and security →
  Use secure DNS* so Chrome resolves through the VPN instead of skipping it.
- **Captive portals** are detected automatically; filtering pauses until you log in.
- **Honest note:** DNS filtering removes ad/tracker domains, but first-party ads
  served from the same domain as the content (e.g. YouTube's own video ads, some
  social feed ads) cannot be blocked by DNS alone. nullroute does not fake that.

## Build & install

```bash
# Point at your Android SDK (JDK 17 required)
export ANDROID_HOME="$HOME/Applications/android-sdk-35"

# Build
./gradlew assembleDebug

# Install on a connected device
adb install -r app/build/outputs/apk/debug/nullroute-debug.apk

# JVM unit tests (headless, no emulator)
./gradlew testDebugUnitTest

# Full milestone gate (static invariants + build + tests)
./scripts/verify.sh

# Release gate (adds final artifact & GitHub-readiness checks)
./scripts/verify.sh --final
```

The repository layout is a single Gradle module: `app/` contains the Kotlin source
(`io.github.atharvashelkeatwork.nullroute` package), Compose UI, bundled assets and JVM
tests under `app/src/test/`. Debug builds produce
`app/build/outputs/apk/debug/nullroute-debug.apk`.

## License

MIT © 2026 Atharva Shelke. See [LICENSE](LICENSE).
