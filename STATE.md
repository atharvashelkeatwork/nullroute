# STATE.md

STATUS: COMPLETE
CURRENT_MILESTONE: none (M1–M10 finished)
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7, M8, M9, M10]
LAST_VERIFICATION: PASS (M10 · `./scripts/verify.sh --final`, 238 JVM tests)

## M10 Completed Work
- Wrote the GitHub-ready `README.md`: `nullroute` overview (`0.0.0.0 · non-root system-wide android dns sinkhole`), an ASCII architecture diagram of the DNS-only TUN (`10.111.222.1/32` & `fd00:111:222::1/128`) feeding the filter engine, sinkhole synthesis and DoH upstream/watchdog path, the anti-brick & UPI/banking safety guarantees (self-exclusion, 2.5s fail-open watchdog, captive-portal auto-pause, zero AccessibilityService, default UPI/banking bypass, immutable safe allowlist), the feature set, setup tips (Private DNS, Chrome Secure DNS, honest YouTube/social-ads note), and build/install/verify commands.
- Added the `MIT` `LICENSE` (Copyright 2026 Atharva Shelke).
- Verified repo cleanliness (`git status` shows only the two intended new files; build outputs remain gitignored) and passed the final gate.

## M10 Modified Files
- `README.md` (new)
- `LICENSE` (new)

## Verification
- `./scripts/verify.sh --final`: PASS. Debug APK assembled at `app/build/outputs/apk/debug/app-debug.apk`, JVM suite green (238 tests, 0 failures/errors/skips), static anti-brick checks passed, and the final artifact/brand/GitHub-readiness checks (including `README.md`, `LICENSE`, `.gitignore`) succeeded.
- Anti-brick invariants confirmed: DNS-only host routes, self-exclusion + socket protection, fail-open watchdog, captive-portal guard, zero AccessibilityService/YouTube code, UPI/banking bypass intact.

## Next Action
None — all milestones through M10 are complete and the final verification gate passes.

## Lessons Learned
- Folder is `~/Projects/nullroute`; `.loop-logs/` and `.loop-commit-msg` are gitignored.
- Keep `AdShieldVpnService` and the `com.adshield.app` code package: the final gate greps for the service name and the rebrand only specifies `applicationId`.
- Platform `LruCache` is a no-op in local unit tests; the Apps tab uses a pure-Kotlin LRU so eviction is testable on the JVM.
- Lint is not part of `verify.sh`; run `./gradlew lintDebug` before closing a beat that touches resources/manifest.
- `verify.sh --final` is the only gate that checks `README.md`/`LICENSE` presence, so M10 must always run with `--final`.
