#!/usr/bin/env bash
set -euo pipefail

FINAL_MODE=false
[[ "${1:-}" == "--final" ]] && FINAL_MODE=true

echo "=== [1/4] Checking Anti-Brick, Privacy & Brand Static Invariants ==="
if [ -d "app/src/main" ]; then
  if grep -rnE 'addRoute\s*\(\s*"0\.0\.0\.0"\s*,\s*0\s*\)|addRoute\s*\(\s*"::"\s*,\s*0\s*\)' app/src/main; then
    echo "FAIL: Full-tunnel route detected! Must use DNS-only routing."
    exit 1
  fi
  if grep -rl "VpnService" app/src/main >/dev/null 2>&1; then
    if ! grep -rn "addDisallowedApplication" app/src/main >/dev/null 2>&1; then
      echo "FAIL: VpnService present without addDisallowedApplication() self-exclusion!"
      exit 1
    fi
  fi
  if grep -rn "AccessibilityService\|BIND_ACCESSIBILITY_SERVICE" app/src/main >/dev/null 2>&1; then
    echo "FAIL: AccessibilityService detected! Must remain removed for UPI/GPay compatibility."
    exit 1
  fi
  if [ -d "app/src/main/java/com/adshield/app/youtube" ] || [ -f "app/src/main/java/com/adshield/app/ui/AdFreeYouTubeScreen.kt" ]; then
    echo "FAIL: YouTube companion files still exist!"
    exit 1
  fi
fi

echo "=== [2/4] Building Debug APK ==="
[ -f "./gradlew" ] || { echo "FAIL: ./gradlew missing."; exit 1; }
chmod +x ./gradlew
./gradlew assembleDebug --no-daemon

echo "=== [3/4] Running JVM Unit Tests ==="
./gradlew testDebugUnitTest --no-daemon

echo "=== [4/4] Final Artifact, Brand & GitHub Readiness Checks ==="
if [ "$FINAL_MODE" = true ]; then
  APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
  [ -f "$APK_PATH" ] || { echo "FAIL: Expected APK not found at $APK_PATH"; exit 1; }

  for req in "AdShieldVpnService" "DomainFilterEngine" "UpstreamDnsClient" "ConnectivityWatchdog"; do
    grep -rn "$req" app/src/main >/dev/null 2>&1 || { echo "FAIL: Missing required component: $req"; exit 1; }
  done

  grep -q 'nullroute' app/src/main/res/values/strings.xml || { echo "FAIL: App name not rebranded to nullroute"; exit 1; }
  [ -f "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml" ] || { echo "FAIL: Missing adaptive launcher icon"; exit 1; }
  [ -f "app/src/main/res/drawable/ic_launcher_monochrome.xml" ] || { echo "FAIL: Missing Material You monochrome icon"; exit 1; }
  [ -f "README.md" ] || { echo "FAIL: Missing README.md"; exit 1; }
  [ -f "LICENSE" ] || { echo "FAIL: Missing LICENSE"; exit 1; }
  [ -f ".gitignore" ] || { echo "FAIL: Missing .gitignore"; exit 1; }

  echo "PASS: All final checks succeeded. APK ready at $APK_PATH"
else
  echo "PASS: Milestone checks succeeded."
fi
