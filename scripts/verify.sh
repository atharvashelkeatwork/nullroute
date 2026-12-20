#!/usr/bin/env bash
set -euo pipefail

FINAL_MODE=false
[[ "${1:-}" == "--final" ]] && FINAL_MODE=true

echo "=== [1/4] Checking Anti-Brick, Privacy, Notification & Adaptive Icon Invariants ==="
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
  if grep -rn "POST_NOTIFICATIONS" app/src/main >/dev/null 2>&1; then
    echo "FAIL: POST_NOTIFICATIONS detected! Remove it to keep VPN notification hidden (Option A)."
    exit 1
  fi
  VPN_SERVICE="app/src/main/java/com/adshield/app/vpn/AdShieldVpnService.kt"
  grep -q "IMPORTANCE_MIN" "$VPN_SERVICE" || { echo "FAIL: VPN notification channel must use IMPORTANCE_MIN"; exit 1; }
  grep -q "setShowBadge(false)" "$VPN_SERVICE" || { echo "FAIL: VPN notification channel must disable badges"; exit 1; }
  grep -q "VISIBILITY_SECRET" "$VPN_SERVICE" || { echo "FAIL: VPN notification must be hidden on the lock screen"; exit 1; }
  grep -q 'android:icon="@mipmap/ic_launcher"' app/src/main/AndroidManifest.xml || { echo "FAIL: Manifest must use the adaptive launcher icon"; exit 1; }
  grep -q 'android:roundIcon="@mipmap/ic_launcher_round"' app/src/main/AndroidManifest.xml || { echo "FAIL: Manifest must use the adaptive round launcher icon"; exit 1; }
  LEGACY_ICONS="$(find app/src/main/res -type f \( -name '*.png' -o -name '*.webp' -o -name '*.jpg' -o -name '*.jpeg' \) -path '*/mipmap-*/*' -print)"
  if [ -n "$LEGACY_ICONS" ]; then
    echo "FAIL: Legacy bitmap launcher icons conflict with adaptive icons:"
    echo "$LEGACY_ICONS"
    exit 1
  fi
  if [ -d "app/src/main/java/com/adshield/app/youtube" ] || [ -f "app/src/main/java/com/adshield/app/ui/AdFreeYouTubeScreen.kt" ]; then
    echo "FAIL: YouTube companion files still exist!"
    exit 1
  fi

  # Deterministic Adaptive Icon Safe-Zone Geometry Validator (prevents clipping on any launcher)
  python3 - <<'PY'
import math, re, sys, xml.etree.ElementTree as ET
from pathlib import Path

NS = "{http://schemas.android.com/apk/res/android}"
for mip in ["ic_launcher.xml", "ic_launcher_round.xml"]:
    p = Path("app/src/main/res/mipmap-anydpi-v26") / mip
    if not p.exists():
        sys.exit(f"FAIL: Missing adaptive icon definition: {p}")
    txt = p.read_text()
    for tag in ("<adaptive-icon", "<background", "<foreground", "<monochrome"):
        if tag not in txt:
            sys.exit(f"FAIL: {p} missing required {tag} layer")

for layer in ["ic_launcher_foreground.xml", "ic_launcher_monochrome.xml"]:
    p = Path("app/src/main/res/drawable") / layer
    if not p.exists():
        sys.exit(f"FAIL: Missing icon layer: {p}")
    root = ET.parse(p).getroot()
    vw = float(root.attrib.get(f"{NS}viewportWidth", "0"))
    vh = float(root.attrib.get(f"{NS}viewportHeight", "0"))
    if vw != 108.0 or vh != 108.0:
        sys.exit(f"FAIL: {p} viewport must be 108x108 (got {vw}x{vh})")
    pts = []
    for path_el in root.findall(".//path"):
        d = path_el.attrib.get(f"{NS}pathData", "")
        tokens = re.findall(r"[MLHVZmlhvz]|-?\d+(?:\.\d+)?", d)
        x = y = 0.0
        cmd = None
        i = 0
        while i < len(tokens):
            t = tokens[i]
            if t.isalpha():
                cmd = t
                i += 1
                continue
            if cmd in ("M", "L"):
                x, y = float(t), float(tokens[i + 1]); pts.append((x, y)); i += 2
            elif cmd in ("m", "l"):
                x += float(t); y += float(tokens[i + 1]); pts.append((x, y)); i += 2
            elif cmd == "H":
                x = float(t); pts.append((x, y)); i += 1
            elif cmd == "h":
                x += float(t); pts.append((x, y)); i += 1
            elif cmd == "V":
                y = float(t); pts.append((x, y)); i += 1
            elif cmd == "v":
                y += float(t); pts.append((x, y)); i += 1
            else:
                i += 1
    if not pts:
        sys.exit(f"FAIL: No drawable points found in {p}")
    max_r = max(math.hypot(px - 54.0, py - 54.0) for px, py in pts)
    span_x = max(px for px, _ in pts) - min(px for px, _ in pts)
    span_y = max(py for _, py in pts) - min(py for _, py in pts)
    if max_r > 30.0:
        sys.exit(f"FAIL: {p} exceeds safe-zone circle! max radius={max_r:.2f}dp (limit <= 30.0dp)")
    if span_x < 24.0 or span_y < 24.0:
        sys.exit(f"FAIL: {p} mark too small ({span_x}x{span_y}dp)")
    print(f"OK: {layer} safe-zone verified (span={span_x:.0f}x{span_y:.0f}dp, max_radius={max_r:.2f}dp <= 30dp)")
PY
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
  [ -f "README.md" ] || { echo "FAIL: Missing README.md"; exit 1; }
  [ -f "LICENSE" ] || { echo "FAIL: Missing LICENSE"; exit 1; }
  [ -f ".gitignore" ] || { echo "FAIL: Missing .gitignore"; exit 1; }

  echo "PASS: All final checks succeeded. APK ready at $APK_PATH"
else
  echo "PASS: Milestone checks succeeded."
fi
