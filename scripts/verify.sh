#!/usr/bin/env bash
set -euo pipefail

FINAL_MODE=false
[[ "${1:-}" == "--final" ]] && FINAL_MODE=true

echo "=== [1/4] Checking Anti-Brick & Privacy Static Invariants ==="
if [ -d "app/src/main" ]; then
  # Forbid full-tunnel routing (0.0.0.0/0 or ::/0)
  if grep -rnE 'addRoute\s*\(\s*"0\.0\.0\.0"\s*,\s*0\s*\)|addRoute\s*\(\s*"::"\s*,\s*0\s*\)' app/src/main; then
    echo "FAIL: Full-tunnel route detected! Must use DNS-only routing."
    exit 1
  fi

  # If VpnService exists, enforce self-exclusion
  if grep -rl "VpnService" app/src/main >/dev/null 2>&1; then
    if ! grep -rn "addDisallowedApplication" app/src/main >/dev/null 2>&1; then
      echo "FAIL: VpnService present without addDisallowedApplication() self-exclusion!"
      exit 1
    fi
  fi

  # If AccessibilityService exists, enforce package scoping to YouTube
  if grep -rl "AccessibilityService" app/src/main >/dev/null 2>&1; then
    if ! grep -rn "com.google.android.youtube" app/src/main/res/xml >/dev/null 2>&1; then
      echo "FAIL: AccessibilityService present without android:packageNames scoped to YouTube in res/xml!"
      exit 1
    fi
  fi
fi

# Check M7 MainActivity configChanges when M7 is active
  if grep -q "M7" STATE.md && grep -q "STATUS: COMPLETE" STATE.md; then
    if ! grep -q "configChanges" app/src/main/AndroidManifest.xml; then
      echo "FAIL: MainActivity missing android:configChanges for YouTube fullscreen rotation!"
      exit 1
    fi
  fi

echo "=== [2/4] Building Debug APK ==="
if [ ! -f "./gradlew" ]; then
  echo "FAIL: ./gradlew missing."
  exit 1
fi
chmod +x ./gradlew
./gradlew assembleDebug --no-daemon

echo "=== [3/4] Running JVM Unit Tests ==="
./gradlew testDebugUnitTest --no-daemon

echo "=== [4/4] Final Artifact & Component Checks ==="
if [ "$FINAL_MODE" = true ]; then
  APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
  if [ ! -f "$APK_PATH" ]; then
    echo "FAIL: Expected APK not found at $APK_PATH"
    exit 1
  fi
  for req in \
    "AdShieldVpnService" \
    "DomainFilterEngine" \
    "UpstreamDnsClient" \
    "ConnectivityWatchdog" \
    "YouTubeAdSkipAccessibilityService" \
    "YouTubeAdSkipController" \
    "AdFreeYouTubeScreen" \
    "YouTubeUrlFilter"; do
    if ! grep -rn "$req" app/src/main >/dev/null 2>&1; then
      echo "FAIL: Missing required component: $req"
      exit 1
    fi
  done
  echo "PASS: All final checks succeeded. APK ready at $APK_PATH"
else
  echo "PASS: Milestone checks succeeded."
fi
