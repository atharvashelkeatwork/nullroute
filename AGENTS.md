# AGENTS.md — AdShield Android Loop Rules

## Mission
Build a non-root, system-wide Android ad blocker (Kotlin, Jetpack Compose, Material 3, minSdk 26, targetSdk 35) with:
1. A DNS-only local `VpnService` blocking system-wide app/browser ads without ever bricking internet access.
2. A dual YouTube Companion:
   - Official YouTube app Auto-Skip & Auto-Mute (`AccessibilityService`).
   - Built-in Ad-Free YouTube WebView tab inside the app.

## Environment & Tooling (Linux Mint)
- JDK 17, Android SDK 35, Build-Tools 35.0.0, Platform-Tools, and the `android` CLI are preinstalled at `/home/atharva/Applications/android-sdk-35`.
- NEVER download another Android SDK or overwrite `~/.androidrc`.
- Always quote `"$ANDROID_HOME"` in shell commands.
- Use the preinstalled `android-cli` skill (`android info`, `android create`, `android build`) when helpful, and gate every milestone with `./scripts/verify.sh`.

## Non-Negotiable Anti-Brick & Safety Invariants
1. **DNS-Only TUN Routing:** NEVER add `0.0.0.0/0` or `::/0` routes to `VpnService.Builder`. ONLY route dummy DNS resolver IPs (`10.111.222.1/32` and `fd00:111:222::1/128`). All non-DNS traffic MUST bypass the TUN interface.
2. **Self-Exclusion:** ALWAYS call `builder.addDisallowedApplication(packageName)` for this app's own package AND `protect(socket)` on every upstream UDP/TCP socket to prevent routing loops.
3. **Fail-Open Watchdog:** Upstream DNS resolution MUST enforce a strict timeout (<= 2500ms), automatic fallback to secondary upstream (`1.1.1.1` / `9.9.9.9` DoH + UDP), and fail-open recovery if 5 consecutive non-blocked queries fail. Never blackhole general internet access.
4. **Captive Portal Guard:** Detect `NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL` via `ConnectivityManager.NetworkCallback`. Automatically pause filtering while a captive portal is active and resume once validated.
5. **No Blind HTTPS MITM:** Do NOT install root CAs or decrypt system-wide TLS traffic. Maintain an immutable safe-allowlist (`assets/safe_allowlist.txt`) covering captive-portal checks, OS updates, and critical banking/UPI/auth endpoints.
6. **Private DNS Detection:** Check `LinkProperties.isPrivateDnsActive()`. If active, show a clear UI banner explaining that Android Private DNS bypasses local VPN DNS filtering.
7. **Scoped Accessibility Privacy:** `YouTubeAdSkipAccessibilityService` MUST be strictly scoped via `android:packageNames="com.google.android.youtube"` in its XML config. Never inspect or log events from other apps, and always restore the user's original media volume after muting an ad.

## Beat Execution Protocol
On every iteration:
1. Read `STATE.md`, `SPEC.md`, and `GUIDANCE.md` (if present). Work ONLY on `CURRENT_MILESTONE`.
2. Implement code and JVM unit tests for that milestone only. Keep diffs focused.
3. Run `./scripts/verify.sh`. Fix every compiler, lint, or test failure before ending the beat.
4. Update `STATE.md` with completed work, modified files, verification summary, next milestone, and any edge cases under `## Lessons Learned`.
5. Only set `STATUS: COMPLETE` in `STATE.md` when ALL milestones M1–M6 are done and `./scripts/verify.sh --final` exits 0.
