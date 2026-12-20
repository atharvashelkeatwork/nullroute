# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M12
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9, M10, M11]
LAST_VERIFICATION: PASS (M1-M11)

## Next Action
Implement Milestone M12 in SPEC.md: move all main/test Kotlin packages from com.adshield.app to io.github.atharvashelkeatwork.nullroute, rename AdShieldVpnService/AdShieldTileService and all remaining AdShield identifiers to NullRoute, configure Gradle archivesName = "nullroute" so output is nullroute-debug.apk, run ./gradlew clean, update README.md, write .loop-commit-msg, and pass ./scripts/verify.sh --final.

## Lessons Learned
- Keep TUN routing strictly DNS-only (10.111.222.1/32 and fd00:111:222::1/128), zero AccessibilityService, zero POST_NOTIFICATIONS, and adaptive icon mark within 30dp safe-zone radius.
- Zero legacy AdShield/com.adshield references allowed in app/src or app/build.gradle.kts; APK must be app/build/outputs/apk/debug/nullroute-debug.apk.
