# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: none (M1-M8 complete)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8]
LAST_VERIFICATION: PASS (./scripts/verify.sh --final)

## Milestone M8 Summary
- Removed the YouTube-only AccessibilityService from AndroidManifest.xml and
  deleted res/xml/youtube_ad_skip_service_config.xml and the
  accessibility_service_description string.
- Deleted the entire com.adshield.app.youtube package (main + tests), the
  built-in YouTube WebView tab (AdFreeYouTubeScreen, YouTubeScreen,
  YouTubeWebController) and the YouTube bottom-navigation entry. Navigation is
  now exactly four tabs: Dashboard, Logs, Apps, Lists.
- Removed the YouTube Auto-Skip dashboard card and all related UI state,
  preferences and callbacks from MainActivity/AdShieldApp/DashboardScreen.
- Added DefaultBypassPackages: on first launch (or migration) installed UPI and
  banking apps (GPay, PhonePe, Paytm, BHIM, CRED, HDFC, iMobile, YONO SBI,
  Axis, HDFC Digital Rupee) are pre-added to the per-app bypass list. The
  seeding runs once (VpnPreferences.bypassDefaultsSeeded) and every entry stays
  user-toggleable in the Apps tab. Manifest <queries> declares the packages so
  Android 11+ package visibility still detects them.
- Kept the DNS-only VPN, 500k+ rule engine, DoH upstream/watchdog and the
  Material 3 UI intact.

## Modified Files
- app/src/main/AndroidManifest.xml
- app/src/main/res/values/strings.xml
- app/src/main/java/com/adshield/app/MainActivity.kt
- app/src/main/java/com/adshield/app/ui/AdShieldApp.kt
- app/src/main/java/com/adshield/app/ui/AppTab.kt
- app/src/main/java/com/adshield/app/ui/DashboardScreen.kt
- app/src/main/java/com/adshield/app/vpn/VpnPreferences.kt
- app/src/main/java/com/adshield/app/apps/DefaultBypassPackages.kt (new)
- app/src/test/java/com/adshield/app/MainActivityManifestTest.kt
- app/src/test/java/com/adshield/app/filter/BundledBlocklistTest.kt
- app/src/test/java/com/adshield/app/apps/DefaultBypassPackagesTest.kt (new)
- Deleted: app/src/main/java/com/adshield/app/youtube/*,
  app/src/test/java/com/adshield/app/youtube/*,
  app/src/main/java/com/adshield/app/ui/{AdFreeYouTubeScreen,YouTubeScreen,YouTubeWebController}.kt,
  app/src/main/res/xml/youtube_ad_skip_service_config.xml

## Verification
`./scripts/verify.sh --final` exits 0:
- Static invariants: DNS-only routes, addDisallowedApplication self-exclusion,
  zero AccessibilityService, zero YouTube companion files.
- assembleDebug: BUILD SUCCESSFUL.
- testDebugUnitTest: BUILD SUCCESSFUL (includes new DefaultBypassPackagesTest
  and the no-accessibility-service manifest guard).
- Final artifact/component checks: PASS, APK at
  app/build/outputs/apk/debug/app-debug.apk.
- `grep -rniE 'youtube|accessibilityservice' app/src` only matches the negative
  assertion in MainActivityManifestTest.

## Lessons Learned
- Indian UPI apps (GPay) hard-block payments whenever a sideloaded app has an
  AccessibilityService active, even if VPN-bypassed and package-scoped.
- User prefers a lean 4-tab DNS blocker with no YouTube companion modules.
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and
  `fd00:111:222::1/128`).
