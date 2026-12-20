# AGENTS.md — AdShield Android Loop Rules

## Mission
Build a lean, non-root, system-wide Android DNS ad blocker (Kotlin, Jetpack Compose, Material 3, minSdk 26, targetSdk 35) using a DNS-only local `VpnService` with a clean 4-tab UI (**Dashboard, Logs, Apps, Lists**).

## Environment & Tooling (Linux Mint)
- JDK 17, Android SDK 35, Build-Tools 35.0.0, Platform-Tools, and the `android` CLI are preinstalled at `/home/atharva/Applications/android-sdk-35`.
- NEVER download another Android SDK or overwrite `~/.androidrc`.
- Always quote `"$ANDROID_HOME"` in shell commands.
- Gate every milestone with `./scripts/verify.sh`.

## Non-Negotiable Anti-Brick & Compatibility Invariants
1. **DNS-Only TUN Routing:** NEVER add `0.0.0.0/0` or `::/0` routes to `VpnService.Builder`. ONLY route dummy DNS resolver IPs (`10.111.222.1/32` and `fd00:111:222::1/128`). All non-DNS traffic MUST bypass the TUN interface.
2. **Self-Exclusion:** ALWAYS call `builder.addDisallowedApplication(packageName)` for this app's own package AND `protect(socket)` on every upstream UDP/TCP socket to prevent routing loops.
3. **Fail-Open Watchdog:** Upstream DNS resolution MUST enforce a strict timeout (<= 2500ms), automatic fallback to secondary upstream (`1.1.1.1` / `9.9.9.9` DoH + UDP), and fail-open recovery if 5 consecutive non-blocked queries fail. Never blackhole general internet access.
4. **Captive Portal Guard:** Detect `NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL` via `ConnectivityManager.NetworkCallback`. Automatically pause filtering while a captive portal is active and resume once validated.
5. **No Blind HTTPS MITM:** Do NOT install root CAs or decrypt system-wide TLS traffic. Maintain an immutable safe-allowlist (`assets/safe_allowlist.txt`).
6. **Private DNS Detection:** Check `LinkProperties.isPrivateDnsActive()`. If active, show a clear UI banner explaining that Android Private DNS bypasses local VPN DNS filtering.
7. **Zero Accessibility / Zero YouTube Modules:** NEVER declare an `AccessibilityService` in `AndroidManifest.xml` (blocks UPI/GPay payments and trips Play Protect) and do NOT include a built-in YouTube WebView tab.

## Beat Execution Protocol
On every iteration:
1. Read `STATE.md`, `SPEC.md`, and `GUIDANCE.md` (if present). Work ONLY on `CURRENT_MILESTONE`.
2. Implement code and JVM unit tests for that milestone only. Keep diffs focused.
3. Run `./scripts/verify.sh`. Fix every compiler, lint, or test failure before ending the beat.
4. Update `STATE.md` with completed work, modified files, verification summary, and next milestone.
5. Only set `STATUS: COMPLETE` in `STATE.md` when ALL milestones through M8 are finished and `./scripts/verify.sh --final` exits 0.
