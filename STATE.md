# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: none (M1–M11 finished)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9, M10, M11]
LAST_VERIFICATION: PASS (M11 · `./scripts/verify.sh --final`, 241 JVM tests)

## M11 Completed Work
- Removed the `POST_NOTIFICATIONS` manifest permission, the runtime permission launcher and the launch-time prompt from `MainActivity`; the app no longer asks for notification access while `startForeground(...)` keeps the VPN alive.
- Configured the VPN notification channel as `IMPORTANCE_MIN`, disabled badges, set lock-screen visibility to `VISIBILITY_SECRET`, disabled sound/vibration, and made the ongoing notification silent and secret. `updateNotification()` now skips work when notifications are disabled and documents the intentional no-permission path.
- Kept the verified 36x36 `n·` adaptive icon geometry (foreground and monochrome marks inside the 30dp safe-radius) and confirmed the manifest uses `@mipmap/ic_launcher` / `@mipmap/ic_launcher_round` with no legacy bitmap mipmaps.
- Documented the silent foreground notification in `README.md`.
- Added JVM regression tests for the absent notification permission, adaptive launcher icon references and absence of legacy bitmap mipmaps; extended `verify.sh` with notification-channel, manifest-icon, bitmap-mipmap and icon safe-zone checks.

## M11 Modified Files
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/adshield/app/MainActivity.kt`
- `app/src/main/java/com/adshield/app/vpn/AdShieldVpnService.kt`
- `app/src/main/res/drawable/ic_launcher_background.xml`
- `app/src/main/res/drawable/ic_launcher_foreground.xml`
- `app/src/main/res/drawable/ic_launcher_monochrome.xml`
- `app/src/test/java/com/adshield/app/MainActivityManifestTest.kt`
- `scripts/verify.sh`
- `README.md`

## Verification
- `./scripts/verify.sh --final`: PASS. Debug APK assembled, 241 JVM tests passed with 0 failures/errors/skips, and all static, brand, artifact and GitHub-readiness checks succeeded.
- `./gradlew lintDebug`: PASS (warnings only; no lint errors).
- Anti-brick invariants confirmed: DNS-only host routes, self-exclusion + socket protection, fail-open watchdog, captive-portal guard, zero AccessibilityService/YouTube code, UPI/banking bypass intact.

## Next Action
None — all milestones through M11 are complete and the final verification gate passes.

## Lessons Learned
- Adaptive icon foreground/monochrome marks MUST stay within radius <= 30dp from center (54,54) on a 108x108 viewport so no launcher mask ever clips them; enforced automatically by scripts/verify.sh.
- Omitting POST_NOTIFICATIONS on targetSdk 35 lets VpnService run legally as a foreground service with zero notification shade clutter on Android 13-15; `startForeground` still must run, and direct `notify()` refreshes should be best-effort.
