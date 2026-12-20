# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: none (M1-M12 complete)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9, M10, M11, M12]
LAST_VERIFICATION: PASS (M1-M12, ./scripts/verify.sh --final)

## This Beat (M12) — Completed Work
- Moved every main/test Kotlin source from `app/src/main/java/com/adshield/app/`
  and `app/src/test/java/com/adshield/app/` to
  `app/src/main/java/io/github/atharvashelkeatwork/nullroute/` and
  `app/src/test/java/io/github/atharvashelkeatwork/nullroute/`; the legacy
  `com/adshield/` tree is fully removed.
- Rewrote all `package` declarations, imports, manifest component references,
  SharedPreferences names (`nullroute_vpn`, `nullroute_user_rules`,
  `nullroute_filter_lists`), log tags, thread names and comments to nullroute.
- Renamed `AdShieldVpnService` → `NullRouteVpnService` and
  `AdShieldTileService` → `NullRouteTileService` (files + all call sites in
  `MainActivity`, `VpnBootReceiver`, tile service, manifest).
- Set `namespace = "io.github.atharvashelkeatwork.nullroute"` to match
  `applicationId`, and added `base { archivesName.set("nullroute") }` so debug
  builds output `app/build/outputs/apk/debug/nullroute-debug.apk`.
- Ran `./gradlew clean` before building so no stale `app-debug.apk` remains.
- Updated `README.md` to reference `NullRouteVpnService`, `nullroute-debug.apk`
  and the `io.github.atharvashelkeatwork.nullroute` package structure.

## Modified Files
- `app/build.gradle.kts` (namespace, archivesName)
- `app/src/main/AndroidManifest.xml`
- All files under `app/src/main/java/io/github/atharvashelkeatwork/nullroute/`
- All files under `app/src/test/java/io/github/atharvashelkeatwork/nullroute/`
- `app/src/main/assets/default_blocklist.txt`, `app/src/main/assets/safe_allowlist.txt`
- `README.md`, `STATE.md`, `.loop-commit-msg`

## Verification Summary
- `./gradlew clean` → BUILD SUCCESSFUL
- `./gradlew assembleDebug --no-daemon` → BUILD SUCCESSFUL,
  APK at `app/build/outputs/apk/debug/nullroute-debug.apk`
- `./gradlew testDebugUnitTest --no-daemon` → BUILD SUCCESSFUL,
  241 tests / 36 suites, 0 failures, 0 errors, 0 skipped
- `./scripts/verify.sh --final` → PASS: all static invariants (DNS-only TUN,
  self-exclusion, zero AccessibilityService, zero POST_NOTIFICATIONS, zero
  legacy adshield references, adaptive-icon safe zone), APK artifact, brand and
  GitHub-readiness checks succeeded.
- `grep -rni "adshield" app/src app/build.gradle.kts` → no matches.

## Next Action
None — all milestones M1-M12 are complete and the final release gate passes.
