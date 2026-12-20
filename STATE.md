# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M10
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9]
LAST_VERIFICATION: PASS (M9 · 238 JVM tests)

## M9 Completed Work
- Rebranded the shipped app to `nullroute`: `rootProject.name`, `applicationId = "com.nullroute.app"`, launcher label, notification channel, Quick Settings tile, VPN session name, User-Agent and every user-visible string. Internal package/class names stayed stable because `verify.sh --final` requires `AdShieldVpnService`.
- Implemented Concept 2 (`n·`) brand assets: adaptive background/foreground, Material You monochrome layer, round/adaptive mipmaps and the 24dp `ic_nullroute` status/notification mark; removed the old shield drawable.
- Added the JetBrains Mono family (Regular/Medium/Bold TTF) and `NullRouteTheme` with the Dark TUI and Light Paper palettes, `SYSTEM`/`DARK`/`LIGHT` modes persisted in `nullroute_ui` preferences and a 1-tap dashboard pill. Tabular numerals are applied to counters, timestamps, rule counts and list metrics; shapes use 4dp/6dp radii with 1dp hairline borders.
- Integrated `androidx.core:core-splashscreen` with mode-aware splash colours and the `n·` mark, plus runtime system-bar icon contrast when the theme override differs from the system setting.
- Rebuilt the UX tempo: flat 4-tab terminal navigation with a 2dp active rule and 180ms crossfade backed by `SaveableStateHolder`, optimistic master toggle, calibrated haptics on every primary control, async `AppIconCache`/`AppIconLoader` for the Apps tab, and a Logs tab with `ALL`/`BLOCKED`/`ALLOWED` chips, 150ms debounced search, stable keys/content types and Undo snackbars for Allow/Block.
- Fixed the lint errors surfaced this beat (Private DNS API guard, API-27 theme attrs, tile deprecation, foreground-service permission note).

## M9 Modified Files
- Build/branding: `settings.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/{strings,themes,colors}.xml`, `app/src/main/res/values-night/{themes,colors}.xml`
- Brand assets: `app/src/main/res/drawable/{ic_launcher_background,ic_launcher_foreground,ic_launcher_monochrome,ic_nullroute}.xml`, `app/src/main/res/mipmap-anydpi-v26/{ic_launcher,ic_launcher_round}.xml`, `app/src/main/res/font/jetbrains_mono_{regular,medium,bold}.ttf`
- Theme/UX: `ui/Theme.kt`, `ui/ThemeMode.kt`, `ui/ThemePreferences.kt`, `ui/Haptics.kt`, `ui/NullRouteApp.kt` (replaces `AdShieldApp.kt`), `ui/AppTab.kt`, `ui/Components.kt`, `ui/DashboardScreen.kt`, `ui/LogsScreen.kt`, `ui/AppsScreen.kt`, `ui/ListsScreen.kt`, `apps/AppIconCache.kt`, `MainActivity.kt`
- Services/engine touch-ups: `vpn/AdShieldVpnService.kt`, `vpn/AdShieldTileService.kt`, `vpn/PrivateDnsDetector.kt`, `vpn/VpnTunConfig.kt`, `filter/FilterListManager.kt`
- Tests: `apps/AppIconCacheTest.kt`, `ui/ThemeModeTest.kt` (log filtering remains covered by `log/QueryLogStoreTest.kt`)

## Verification
- `./scripts/verify.sh`: PASS. Debug APK assembled, JVM suite green (238 tests, 0 failures/errors/skips), static anti-brick checks passed.
- `./gradlew lintDebug`: PASS after fixes (0 errors; warnings only).
- Anti-brick invariants confirmed: DNS-only host routes, self-exclusion + socket protection, fail-open watchdog, captive-portal guard, zero AccessibilityService/YouTube code, UPI/banking bypass intact.

## Next Action
Implement Milestone M10 in SPEC.md: write `README.md` (overview, ASCII DNS-only TUN diagram, safety guarantees, features, setup tips, build/install commands), add the MIT `LICENSE` (Copyright 2026 Atharva Shelke), verify repo cleanliness and pass `./scripts/verify.sh --final`.

## Lessons Learned
- Folder is `~/Projects/nullroute`; `.loop-logs/` and `.loop-commit-msg` are gitignored.
- Keep `AdShieldVpnService` and the `com.adshield.app` code package: the final gate greps for the service name and the rebrand only specifies `applicationId`.
- Platform `LruCache` is a no-op in local unit tests; the Apps tab uses a pure-Kotlin LRU so eviction is testable on the JVM.
- Lint is not part of `verify.sh`; run `./gradlew lintDebug` before closing a beat that touches resources/manifest.
