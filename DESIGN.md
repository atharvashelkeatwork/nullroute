# DESIGN.md — nullroute Visual Identity & UX Specification

## 1. Brand Identity
- **App Name:** `nullroute` (strictly lowercase in wordmark, launcher label, notification channel, and Quick Settings tile).
- **Wordmark Treatment:** `null` in 65% opacity ink + `route` in 100% ink, set in `JetBrains Mono` Bold, `-0.03em` tracking.
- **Tagline:** `0.0.0.0 · system-wide dns sinkhole`

## 2. Logo — Concept 2: Broken Route Monogram (`n·`)
Strict orthogonal pixel-grid geometry. Zero gradients, zero drop shadows, zero bevels.
- **Adaptive Icon Background (`res/drawable/ic_launcher_background.xml`):**
  - Solid warm obsidian `#201D1D`.
- **Adaptive Icon Foreground (`res/drawable/ic_launcher_foreground.xml`, `108dp × 108dp`, viewport `108 × 108`):**
  - Main broken `n` path (`fillColor="#EEEEEE"`): `M28,28 H80 V60 H68 V40 H40 V80 H28 Z`
  - Terminated dead-end square block (`fillColor="#4B4B4B"`): `M68,68 H80 V80 H68 Z`
- **Material You Monochrome Icon (`res/drawable/ic_launcher_monochrome.xml`, `108dp × 108dp`):**
  - Main path (`fillColor="#FFFFFF"`): `M28,28 H80 V60 H68 V40 H40 V80 H28 Z`
  - Terminated block (`fillColor="#FFFFFF"`, `fillAlpha="0.50"`): `M68,68 H80 V80 H68 Z`
- **Adaptive Icon XML (`res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`):**
  - Wire `<background>`, `<foreground>`, and `<monochrome>`.
- **Status Bar, Notification, Quick Settings Tile & In-App Mark (`res/drawable/ic_nullroute.xml`, `24dp × 24dp`, viewport `24 × 24`):**
  - Main path (`fillColor="#FFFFFF"`): `M4,4 H20 V14 H16 V8 H8 V20 H4 Z`
  - Terminated block (`fillColor="#FFFFFF"`): `M16,16 H20 V20 H16 Z`

## 3. Dual Signature Palettes (Follow System + 1-Tap Override)
Theme preference persisted in preferences: `SYSTEM` (default), `DARK`, `LIGHT`.
Top bar on Dashboard displays a 1-tap theme cycle pill (`AUTO` / `DARK` / `LIGHT`) with haptic feedback.

### Dark TUI Palette (OpenCode Terminal)
- `canvas`: `#181616` | `surface`: `#201D1D` | `surfaceElevated`: `#2A2626`
- `inkPrimary`: `#FDFCFC` | `inkSecondary`: `#9A9898` | `inkMuted`: `#6E6B6B`
- `hairline`: `#343030` | `hairlineStrong`: `#4A4545`
- `accentActive`: `#30D158` | `accentBlocked`: `#FF453A` | `accentWarn`: `#FF9F0A`

### Light Paper Palette (OpenCode Homepage)
- `canvas`: `#FDFCFC` | `surface`: `#F4F2F2` | `surfaceElevated`: `#EAE7E7`
- `inkPrimary`: `#201D1D` | `inkSecondary`: `#656363` | `inkMuted`: `#8E8B8B`
- `hairline`: `#E2DFDF` | `hairlineStrong`: `#C9C5C5`
- `accentActive`: `#1E8E3E` | `accentBlocked`: `#D93025` | `accentWarn`: `#D97706`

## 4. Typography & Geometry
- **Font:** Bundle `JetBrains Mono` (`res/font/jetbrains_mono_regular.ttf`, `jetbrains_mono_medium.ttf`, `jetbrains_mono_bold.ttf`; fallback to `FontFamily.Monospace` only if offline).
- **Tabular Numerals:** Apply `fontFeatureSettings = "tnum"` on ALL live counters, timestamps, rule counts, and latency badges.
- **Shapes:** Sharp utilitarian radii (`4.dp` chips/badges, `6.dp` cards/buttons/inputs). Flat `0.dp` elevation with crisp `1.dp` hairline borders (`BorderStroke(1.dp, hairline)`). Zero drop shadows or neon glows.

## 5. Google-Grade UX Tempo & Zero-Jank Engineering
- **Instant Cold Start:** `androidx.core:core-splashscreen` with matching dark/light window background and the `n·` mark.
- **Optimistic UI & Tactile Haptics:** Every toggle updates state within 1 frame (`<16ms`) with calibrated Android haptics (`CONFIRM`, `CLOCK_TICK`, `TOGGLE_ON`, `TOGGLE_OFF`) and non-bouncy springs (`Spring.DampingRatioNoBouncy`).
- **120fps Butter-Smooth Lists:**
  - **Apps Tab:** Load `PackageManager` labels and icons asynchronously on `Dispatchers.IO` into an in-memory `LruCache<String, ImageBitmap>`. NEVER decode icons inside `LazyColumn` composition. Use stable `key = { it.packageName }` and `contentType = { "app_row" }`.
  - **Logs Tab:** Stable `key` + `contentType`, 150ms debounced search, instant filter chips (`ALL` · `BLOCKED` · `ALLOWED`), 1-tap Allow/Block pill with an **Undo** Snackbar.
- **Navigation Bar (4 Tabs):** `status` · `logs` · `apps` · `lists` — flat bar with `1.dp` top hairline and `2.dp` active indicator rule, `180ms` `Crossfade` preserving scroll state.
- **Dashboard Layout:**
  1. Top bar: `nullroute` two-tone wordmark + `n·` mark on left; 1-tap theme pill (`AUTO` / `DARK` / `LIGHT`) on right.
  2. Hero Control Card: bordered container with large tactile toggle + terminal status line (`● ACTIVE · 0.0.0.0 sinkhole` / `○ STANDBY` / `▲ PAUSED · captive portal`).
  3. 3-Column Metric Strip (`tnum`): `BLOCKED` · `ALLOWED` · `RULES`.
  4. Upstream DoH Selector strip (`1.1.1.1` · `9.9.9.9` · `8.8.8.8`).
  5. Compact Status & Guardrails rows: Private DNS health, Chrome Secure DNS tip (dismissible), Start on boot toggle.
