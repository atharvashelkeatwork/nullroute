# AGENTS.md — nullroute Android Loop Rules

## Mission
Build `nullroute` — a lean, non-root, system-wide Android DNS sinkhole (Kotlin, Jetpack Compose, Material 3, minSdk 26, targetSdk 35) combining OpenCode's crisp monochrome monospace aesthetic with Google-grade zero-jank UX tempo.

## Environment & Tooling (Linux Mint)
- JDK 17, Android SDK 35, Build-Tools 35.0.0, Platform-Tools, and the `android` CLI are preinstalled at `/home/atharva/Applications/android-sdk-35`.
- NEVER download another Android SDK or overwrite `~/.androidrc`.
- Always quote `"$ANDROID_HOME"` in shell commands.
- Gate every milestone with `./scripts/verify.sh`.

## Non-Negotiable Anti-Brick & Compatibility Invariants
1. **DNS-Only TUN Routing:** NEVER add `0.0.0.0/0` or `::/0` routes to `VpnService.Builder`. ONLY route dummy DNS resolver IPs (`10.111.222.1/32` and `fd00:111:222::1/128`).
2. **Self-Exclusion:** ALWAYS call `builder.addDisallowedApplication(packageName)` for this app's own package AND `protect(socket)` on every upstream UDP/TCP socket.
3. **Fail-Open Watchdog:** Enforce <= 2500ms upstream timeout, automatic fallback to secondary upstream, and fail-open recovery after 5 consecutive non-blocked failures.
4. **Captive Portal Guard:** Auto-pause filtering on `NET_CAPABILITY_CAPTIVE_PORTAL` and resume once validated.
5. **No Blind HTTPS MITM:** Strictly DNS + DoH + host/filter rules + immutable `assets/safe_allowlist.txt`.
6. **Private DNS Detection:** Detect `LinkProperties.isPrivateDnsActive()` and surface a clear UI status row.
7. **Zero Accessibility / Zero YouTube Modules:** NEVER declare an `AccessibilityService` or YouTube WebView tab (preserves UPI/GPay/banking compatibility and Play Protect trust).
8. **Visual & Performance Standard:** Follow `DESIGN.md` strictly (Concept 2 `n·` vector icon, Dark TUI + Light Paper themes with Follow System default, `JetBrains Mono` with `tnum`, async `LruCache` icons, optimistic toggles, haptics).

## Beat Execution & Detailed Git Commit Protocol
On every iteration:
1. Read `STATE.md`, `SPEC.md`, `DESIGN.md`, and `GUIDANCE.md` (if present). Work ONLY on `CURRENT_MILESTONE`.
2. Implement code and JVM unit tests for that milestone only. Keep diffs focused.
3. Run `./scripts/verify.sh`. Fix every compiler, lint, or test failure before ending the beat.
4. Update `STATE.md` with completed work, modified files, verification output summary, and next milestone.
5. **MANDATORY:** Write a detailed, GitHub-ready multi-line Conventional Commit message to `.loop-commit-msg` using this structure:
   - Line 1: `<type>(<scope>): <concise imperative summary <= 72 chars>`
   - Blank line
   - `## Context & Motivation` — why this change was made and what goal it solves
   - `## Key Changes` — bullet list of every key file/module modified and its design rationale
   - `## Verification` — `./scripts/verify.sh` results, test suites run, and anti-brick invariants confirmed
6. Only set `STATUS: COMPLETE` in `STATE.md` when ALL milestones through M10 are finished and `./scripts/verify.sh --final` exits 0.
