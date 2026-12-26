# Contributing to DoctorLestrange

Thanks for your interest in contributing! Here is how to get set up and keep contributions smooth.

## Development Setup

1. **JDK 21** (or Android Studio's bundled JBR)
2. **Android SDK** with Platform **37.0**
3. Clone the repo and verify your environment:
   ```bash
   chmod +x gradlew
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```

## Guidelines

- **Follow existing conventions**: Kotlin official style, Jetpack Compose Material 3, immutable UI state models, and repository/ViewModel separation.
- **Keep it reliable & minimal**: Prefer well-tested Android/Kotlin APIs and avoid adding heavy dependencies unless clearly justified.
- **Test your changes**: Add or update unit/Robolectric tests under `app/src/test/` for bug fixes and new domain/data logic.
- **Protect secrets**: Never commit keystores (`*.jks`, `*.keystore`), `keystore.properties`, `.env`, or GitHub tokens.
- **Check CI locally**: Ensure `./gradlew testDebugUnitTest lintDebug` passes with 0 errors before opening a PR.

## Reporting Bugs & Suggesting Features

- Use the [Bug Report](.github/ISSUE_TEMPLATE/bug_report.yml) template for reproducible crashes, UI glitches, or update/sync issues.
- Use the [Feature Request](.github/ISSUE_TEMPLATE/feature_request.yml) template for ideas and improvements.
- For security issues, follow [SECURITY.md](SECURITY.md) instead of opening a public issue.
