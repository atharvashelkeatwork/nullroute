# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M2
COMPLETED_MILESTONES: [M1]
LAST_VERIFICATION: PASS (./scripts/verify.sh, 23 JVM tests, 0 failures, debug APK built)

## Completed This Beat (M1)
- Bootstrapped the Gradle Android project: `settings.gradle.kts`, root `build.gradle.kts`
  (AGP 8.9.1, Kotlin 2.1.20, Compose compiler plugin), `gradle.properties`,
  Gradle 8.13 wrapper, `app/build.gradle.kts` (compileSdk/targetSdk 35, minSdk 26,
  Compose BOM 2025.04.01), manifest, theme, and a minimal Compose `MainActivity`.
- Implemented the M1 filter core in `app/src/main/java/com/adshield/app/filter/`:
  - `DomainNormalizer` (lowercase, trailing-dot strip, IDN to ASCII, label validation,
    rejects bare IPs and single-label rules).
  - `DomainSuffixTrie` (label-reversed trie for fast subdomain/suffix matching).
  - `FilterRuleParser` (hosts format incl. multi-host lines and inline comments,
    AdGuard `||domain^` / `@@||domain^` with `$modifier` stripping, dedupe,
    skips cosmetic/regex/wildcard/malformed rules and counts them).
  - `ImmutableSafeAllowlist` (no mutators, unmodifiable entries; built only from lines).
  - `FilterRuleSet` + `DomainFilterEngine` with precedence
    SafeAllowlist > UserAllowlist > UserBlocklist > Blocklist exceptions > Blocklist.
- Bundled `assets/default_blocklist.txt` (real ad/tracker domains, mixed hosts and
  AdGuard syntax) and `assets/safe_allowlist.txt` (captive portal, OS updates,
  auth, DNS bootstrap, banking/UPI endpoints).
- Added 23 JVM unit tests: subdomain boundary matching, hosts/AdGuard parsing,
  allowlist precedence, safe-allowlist immutability (UnsupportedOperationException
  on mutation), bundled asset sanity, normalization and malformed-input safety.

## Modified Files
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `.gitignore`
- `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar`, `gradlew`, `gradlew.bat`
- `app/build.gradle.kts`, `app/proguard-rules.pro`
- `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/{strings,themes}.xml`
- `app/src/main/java/com/adshield/app/MainActivity.kt`
- `app/src/main/java/com/adshield/app/filter/{DomainNormalizer,DomainSuffixTrie,FilterRuleParser,ImmutableSafeAllowlist,FilterRuleSet,DomainFilterEngine}.kt`
- `app/src/main/assets/{default_blocklist,safe_allowlist}.txt`
- `app/src/test/java/com/adshield/app/filter/{TestAssets,DomainFilterEngineTest,FilterRuleParserTest,SafeAllowlistTest,BundledBlocklistTest}.kt`

## Verification Summary
`./scripts/verify.sh` → PASS:
- Static anti-brick/privacy invariants: no full-tunnel routes, no forbidden patterns.
- `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` produced.
- `testDebugUnitTest`: 23 tests, 0 failures, 0 errors.
  (DomainFilterEngineTest 11, FilterRuleParserTest 5, SafeAllowlistTest 4, BundledBlocklistTest 3)

## Next Action
M2: implement the pure-Kotlin DNS packet parser/synthesizer (IPv4/IPv6 UDP and TCP
fallback, QNAME/QTYPE/TXID/flags extraction, blocked response synthesis with valid
IPv4 header and UDP/IPv6 pseudo-header checksums) plus wire-format unit tests.

## Lessons Learned
- Rule sources are multi-line text blobs: the engine must split each source by lines
  before parsing, otherwise a whole asset file is treated as one comment line.
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and `fd00:111:222::1/128`); never route `0.0.0.0/0`.
- Keep `YouTubeAdSkipAccessibilityService` strictly scoped to `com.google.android.youtube` in XML config.
- Single-label domains must be rejected as rules (`io` would block a whole TLD); bare IPs
  must be rejected as domains.
