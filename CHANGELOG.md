# Changelog

All notable changes to **DoctorLestrange** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.5] - 2026-12-30

### Fixed
- **Non-Blocking Home Refresh**: Committed fetched repositories and ran release discovery before optional GitHub Pages URL probes (now only run for new/changed homepages or after a 6-hour verification TTL), preventing external `github.io` checks from delaying update detection.
- **Transient Retry & Error Surfacing**: Lowered release fetch concurrency (`Semaphore(2)`), added a single transient retry (350ms backoff) for `IOException` and HTTP `500`/`502`/`503`/`504`, and surfaced partial fetch errors instead of silently returning success.
- **Quota Rotation & Skip Warnings**: Tie-broke equal priority scores by oldest `lastFetchedAt` first, lowered the unauthenticated quota reserve to 4 requests, and surfaced a rate-limit warning whenever any APK or changed repo is skipped due to quota while preserving fetched updates.
- **Fresh Manual Refresh Headers & New App Detection**: Sent `Cache-Control: no-cache` on manual refreshes to bypass stale proxy/edge caches, and included likely Android app repos (Kotlin/Java or Android/APK metadata) in `FORCE_REFRESH` so releases published by CI after `pushed_at` are detected right away.

### Tests
- Added `forceRefreshChecksLikelyAndroidReposEvenBeforeFirstApkAndTieBreaksOldestFirst` in `RepositoryHelpersTest`.

## [0.1.4] - 2026-12-30

### Fixed
- **Home Refresh Detects App Updates Immediately**: Manual refresh from **Home** (and **Web Apps**) now triggers release discovery (`ReleaseScanMode.FORCE_REFRESH`) instead of unconditionally skipping repos cached within the last 60 minutes. Authenticated users and accounts with ≤ 15 non-fork repos check every repo; unauthenticated larger accounts always force-check APK, changed, never-scanned, and stale repos while conserving API quota.
- **Change-Aware Smart Sync**: Tracked `pushedAt`/`updatedAt` changes against cached repository entries so cold-launch syncs immediately re-check repos with new pushes or releases even inside the 60-minute cache window.
- **Queued Manual Refresh During Startup**: Prevented a manual pull-to-refresh on Home from being silently dropped when the initial startup sync is still in flight (`pendingForceRefresh`).
- **False Rate-Limit Warning Prevention**: Checked whether any release candidates actually need fetching before returning a low-quota rate-limit banner.

### Tests
- Added `RepositoryHelpersTest` coverage for `FORCE_REFRESH` (unauthenticated large, authenticated, and small accounts) and `SMART` change-aware candidate selection.

## [0.1.3] - 2026-12-27

*Bugfix release.*

### Fixed
- **Warning & Update Banner Layout**: Redesigned `SyncBanner` (rate limit, offline, and sync error alerts) and tightened the Home updates banner so icons, multi-line text, reset countdowns, dismiss buttons, and action buttons are cleanly formatted, aligned, and vertically centered.
- **Home Updates Spacing**: Avoided reserving an empty `LazyColumn` slot and vertical gap on Home when no app updates are available.

### Added
- **GitHub Token Setup Guide**: Added a compact **How to get a token** link inside the Optional Personal Access Token section in Settings that opens a concise 4-step dialog with direct links to GitHub's fine-grained token page and official GitHub Docs.

## [0.1.2] - 2026-12-27

### Fixed
- **Accent Color Consistency Across Custom Themes**: Derived `secondary`, `secondaryContainer`, and `onSecondaryContainer` from the selected accent color in Dark Graphite, AMOLED Obsidian, Editorial Daylight, and Terminal Phosphor so navigation bar/rail indicators, filter chips, and Material 3 controls now respect the user's accent instead of defaulting to green.
- **Terminal Phosphor Cobalt Override**: Removed the special-case override that forced Cobalt to phosphor green in Terminal Phosphor (and its mini swatch in Settings), so all 6 accent swatches apply accurately.
- **Opaque Tonal Containers & Contrast**: Replaced translucent alpha container roles (`primaryContainer`, `secondaryContainer`, `tertiaryContainer`, `errorContainer`) with opaque surface-tinted containers meeting WCAG AA (≥ 4.5:1) contrast across every theme and accent combination.
- **Primary CTAs & Card Accents**: Switched primary actions and non-status accents—`Open App` and installed app icon badges in App Store, `OFFICIAL HUB` pill/border/CTA and web app cards in Web Apps, `Launch Web App` in Repo Detail, and quick-launch web app icons and stats accents on Home—from hardcoded semantic green (`statusLive` / `StatusLiveDark`) to Material 3 `primary` / `primaryContainer`. Reserved green strictly for semantic status indicators (installed, verified SHA-256, live dots, tips, and authenticated quota).
- **Material You Clarity in Settings**: Kept Material You 100% driven by device wallpaper colors while dimming the accent swatches with a clear note explaining when they are overridden.

### Tests
- Expanded `ThemeContrastTest` to verify accent propagation, opaque tonal containers, and WCAG AA (≥ 4.5:1) contrast across every theme mode and accent preset.

## [0.1.1] - 2026-12-27

### Added
- **HTML-in-Markdown Rendering**: Full rendering support for HTML tables (including alignment, `<thead>`/`<tbody>`, nested lists, and inline formatting), `<details>`/`<summary>` collapsible sections, `<pre><code>` blocks, lists, headings, blockquotes, links, and HTML entities inside repository READMEs.

### Changed
- **Performance & Responsiveness**:
  - Hoisted and cached Markdown parser regexes (`ConcurrentHashMap` for open-tag regexes) to eliminate repeated compilation during README parsing.
  - Moved Markdown block parsing and release asset JSON mapping off the main thread in `RepoDetailViewModel`, caching parsed results across unrelated loading-flag emissions.
  - Kept `InlineMarkdownText` link callbacks stable via `rememberUpdatedState` so `AnnotatedString` is not rebuilt on lambda identity changes.
  - Added Room index on `releases(repoId)` (`MIGRATION_2_3`, database v3) and marked `ReleaseEntity` as `@Immutable` for faster queries and Compose skipping.

### Fixed
- **Repo Detail Reliability**: Surfaced release-fetch errors clearly in the Releases tab and refined documentation link and version handling.
- **WebView Stability**: Guarded JavaScript dialogs and file chooser callbacks against stale or detached WebView instances.

## [0.1.0] - 2026-12-26

### Added
- **Home Dashboard**: Live profile card, 2×2 studio stats strip, update alert banner, quick-launch live web apps carousel, and recently updated repositories list with pull-to-refresh.
- **Android App Store**: Lists exclusively repositories that publish Android `.apk` release assets, with ABI-aware APK selection, direct downloads, in-place installs/updates, self-update detection for `DoctorLestrange`, automatic installed-app matching, and a **Link Installed** app picker.
- **SHA-256 APK Integrity Verification**: Supports GitHub Releases API `digest` fields and sidecar checksum files (`.sha256`, `SHA256SUMS.txt`, GNU/BSD formats) with constant-time verification and pre-install re-verification, plus optional strict "Require checksum" mode.
- **Chromeless Web App Launcher**: Full-screen embedded WebView for `doctorlestrange.github.io` and verified GitHub Pages apps with draggable quick menu, keep-screen-on, optional Android 13+ algorithmic dark mode, `window.print()` bridging, `blob:`/`data:` file export via SAF, file chooser support, JS dialog modals, and automatic renderer crash recovery.
- **Repository Explorer & Detail View**: Search, filter (Web App, Has Release, Language), sort, pin favorites, browse releases and assets, and read GitHub-flavored Markdown READMEs (tables, callouts, task lists, nested lists, copyable code blocks).
- **Themes & Settings**: Five studio themes (Material You, Dark Graphite, AMOLED Obsidian, Editorial Daylight, Terminal Phosphor), 6 accent presets, comfortable/compact card density, configurable start tab and cache TTL, optional local GitHub Personal Access Token for 5,000 req/hr quota, and cache/APK management controls.
- **Offline-First Storage**: Room cache (with v1→v2 migration and transactional sync merges) plus corruption-safe DataStore preferences, with cloud backup exclusions for tokens, cached DB, and downloaded APKs.
- **GitHub Actions CI & Release Workflows**: Automated unit tests, Android Lint, signed R8-minified APK builds, `apksigner` verification, and `.sha256` / `SHA256SUMS.txt` release publishing from SemVer tags.
- **Adaptive Monochrome Icon**: Vector silhouette for Android 13+ themed launcher icons and `drawable-nodpi` bitmap placement.

### Security
- Disabled cleartext HTTP traffic (`usesCleartextTraffic="false"`) and enforced HTTPS across all redirect hops for downloads and checksum files.
- Hardened embedded WebView (no file access, no mixed content, no third-party cookies, no auto popups, origin-checked JS bridge, off-main-thread bounded `data:` URL decoding).
- Guarded against overlapping download temp-file races, path traversal, oversized filenames, and invalid package names.
