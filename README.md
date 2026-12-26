<div align="center">

<img src="app/src/main/res/drawable-nodpi/ic_doctor_emblem.jpg" alt="DoctorLestrange emblem" width="112" />

# DoctorLestrange

**Official Android companion app for discovering, launching, and updating [@DoctorLestrange](https://github.com/DoctorLestrange) Android apps, live web apps, and GitHub repositories.**

[![CI](https://github.com/DoctorLestrange/DoctorLestrange/actions/workflows/ci.yml/badge.svg)](https://github.com/DoctorLestrange/DoctorLestrange/actions/workflows/ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/DoctorLestrange/DoctorLestrange?include_prereleases&style=flat-square&color=7AA2F7)](https://github.com/DoctorLestrange/DoctorLestrange/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-56C2A6.svg?style=flat-square)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024–37)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-A97BFF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)

[Download Latest APK](https://github.com/DoctorLestrange/DoctorLestrange/releases/latest) · [Report a Bug](https://github.com/DoctorLestrange/DoctorLestrange/issues/new?template=bug_report.yml) · [Request a Feature](https://github.com/DoctorLestrange/DoctorLestrange/issues/new?template=feature_request.yml) · [Changelog](CHANGELOG.md)

<br />

<img src="app/src/main/res/drawable-nodpi/img_studio_hero.jpg" alt="DoctorLestrange banner" width="100%" />

</div>

---

## Highlights

- **Dedicated Android App Store** — Lists only repositories that publish real `.apk` releases (never cluttered by web-only or non-Android repos). Supports ABI-aware APK selection, direct downloads, in-place updates, self-updates, and automatic detection of installed apps.
- **SHA-256 Integrity Verification** — Verifies downloaded APKs against GitHub Release API `digest` fields or release checksum sidecars (`.sha256`, `SHA256SUMS.txt`, BSD/GNU formats) using constant-time comparison, and re-verifies the file on disk before launching Android's package installer.
- **Native Web App Launcher** — Opens `doctorlestrange.github.io` and other GitHub Pages projects full-screen without browser chrome, with pinned favorites, recently launched history, keep-screen-on, optional algorithmic dark mode, printing, `blob:`/`data:` file export via SAF, and renderer crash recovery.
- **Repository Explorer & Offline Cache** — Search, filter by language / Web App / Has Release, sort by activity / stars / name / size, browse releases and assets, and read rendered GitHub-flavored Markdown READMEs (tables, callouts, task lists, nested lists, copyable code blocks) cached locally with Room.
- **Five Studio Themes** — **Material You** (dynamic wallpaper colors on Android 12+), **Dark Graphite**, **AMOLED Obsidian**, **Editorial Daylight**, and **Terminal Phosphor**, paired with 6 accent presets and comfortable/compact card densities.
- **Privacy-First & Zero Tracking** — No analytics, ads, telemetry, or third-party tracking SDKs. Optional GitHub Personal Access Token stays strictly on-device (excluded from cloud backups and device transfers) to lift GitHub API rate limits from `60` to `5,000 req/hr`.

---

## App Details

| Field | Value |
| :--- | :--- |
| **App Name** | `DoctorLestrange` |
| **Package Name** | `com.doctorlestrange.store` |
| **Minimum SDK** | Android 7.0 (`minSdk 24`) |
| **Target / Compile SDK** | Android API 37 |
| **Signing Certificate (SHA-256)** | `4A:7D:36:0D:22:84:E6:A7:1C:9D:E1:F8:85:B3:2A:F8:6B:10:21:75:D0:47:57:09:D0:BB:1E:83:99:C8:91:5D` |
| **Distribution** | Signed release APKs + `.sha256` / `SHA256SUMS.txt` on [GitHub Releases](https://github.com/DoctorLestrange/DoctorLestrange/releases) |

> **Verifying your download:** Every release ships both `DoctorLestrange-<tag>.apk.sha256` and `SHA256SUMS.txt`. You can verify manually with `sha256sum -c SHA256SUMS.txt`, and verify the APK signature with `apksigner verify --print-certs DoctorLestrange-<tag>.apk` against the SHA-256 fingerprint above.

---

## Architecture

Built with modern, offline-first Android architecture and zero unnecessary frameworks:

```text
app/src/main/java/com/doctorlestrange/store/
├── AppContainer.kt          # Process-scoped dependency container
├── MainActivity.kt          # Edge-to-edge host & lifecycle resume refresh
├── data/
│   ├── local/               # Room database, entities & DAOs (v2 with migration)
│   ├── preferences/         # DataStore settings (+ corruption handler & boot prefs)
│   ├── remote/              # Retrofit + OkHttp + Moshi GitHub REST API client
│   └── repository/          # GitHubRepository (sync/ETag/pagination) & ApkStoreManager
├── domain/                  # Immutable UI models, SemVer comparator, ABI selector, SHA-256 verifier
├── ui/
│   ├── components/          # Reusable cards, status pills, app picker, GFM Markdown engine
│   ├── navigation/          # Adaptive NavigationBar / NavigationRail + NavHost
│   ├── screens/             # Home, App Store, Web Apps, Repos, Repo Detail, Settings, WebView
│   ├── theme/               # 5 themes, WCAG-checked contrast helpers, tactile spring motion
│   └── viewmodel/           # MainViewModel & RepoDetailViewModel
└── util/                    # Cached ISO date, byte, count & countdown formatters
```

### Tech Stack

| Layer | Technology |
| :--- | :--- |
| **UI** | Jetpack Compose · Material 3 · Adaptive Bar/Rail · Navigation Compose |
| **Async** | Kotlin Coroutines · StateFlow / SharedFlow |
| **Persistence** | Room (`doctorlestrange_cache.db`) · Jetpack DataStore Preferences |
| **Networking** | Retrofit 2 · OkHttp 4 · Moshi (KSP codegen) |
| **Images** | Coil Compose |
| **Testing** | JUnit 4 · Robolectric · Room in-memory tests · Coroutines Test |
| **Build** | AGP 9.1 · Gradle 9.3 · Kotlin 2.4 · KSP · R8 minification & resource shrinking |

---

## Security & Permissions

| Permission | Purpose |
| :--- | :--- |
| `INTERNET` | Fetch repositories, releases, READMEs, icons, and load GitHub Pages apps |
| `ACCESS_NETWORK_STATE` | Support reliable offline/network state handling |
| `REQUEST_INSTALL_PACKAGES` | Hand downloaded `.apk` files off to Android's system Package Installer |

Security highlights:
- `android:usesCleartextTraffic="false"` plus strict HTTPS checks across every redirect hop during APK and checksum downloads.
- GitHub Personal Access Tokens are sent exclusively to `https://api.github.com/` (never to release CDNs or GitHub Pages hosts) and are excluded from Android cloud backups and device transfers via `backup_rules.xml` and `data_extraction_rules.xml`.
- `FileProvider` exports only app-private APK download folders (`Download/apks/` and internal `apks/`).
- The embedded WebView disables file access, mixed content, automatic popups, and third-party cookies, and restricts its JavaScript print/export bridge to trusted HTTPS origins.

For reporting vulnerabilities, see [SECURITY.md](SECURITY.md).

---

## Building from Source

### Prerequisites
- **JDK 21** (or Android Studio's bundled JBR)
- **Android SDK** with Platform **37.0**

### Debug Build & Tests

```bash
chmod +x gradlew
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK will be written to `app/build/outputs/apk/debug/app-debug.apk`.

### Signed Release Build

Provide signing credentials either via a gitignored `keystore.properties` file in the project root:

```properties
storeFile=/path/to/doctorlestrange-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=doctorlestrange
keyPassword=YOUR_KEY_PASSWORD
```

or via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), then run:

```bash
./gradlew assembleRelease -PversionName=0.1.0 -PversionCode=1009
```

The signed, R8-minified APK will be written to `app/build/outputs/apk/release/app-release.apk`.

---

## Automated Releases (GitHub Actions)

- **[CI](.github/workflows/ci.yml)** runs unit tests and Android Lint on pushes to `main` and all pull requests.
- **[Release](.github/workflows/release.yml)** triggers whenever a SemVer tag matching `vMAJOR.MINOR.PATCH` (or `vMAJOR.MINOR.PATCH-prerelease`) is pushed. It verifies the signing keystore, runs tests and lint, builds a signed R8-minified APK with a strictly monotonic `versionCode`, verifies the signature with `apksigner`, generates `.sha256` and `SHA256SUMS.txt` checksums, and publishes the GitHub Release automatically.

Required repository secrets (`Settings → Secrets and variables → Actions`):

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Single-line Base64-encoded contents of the release `.jks` keystore |
| `STORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias (e.g. `doctorlestrange`) |
| `KEY_PASSWORD` | Private key password |

```bash
git tag v0.1.0
git push origin v0.1.0
```

---

## Contributing

Contributions, bug reports, and feature ideas are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

## License

Licensed under the [MIT License](LICENSE) © 2026 DoctorLestrange.
