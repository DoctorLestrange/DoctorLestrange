# Security Policy

## Supported Versions

Security fixes are released on the latest minor/patch version of **DoctorLestrange**.

| Version | Supported |
| :--- | :--- |
| `0.1.x` | Yes |

## Reporting a Vulnerability

If you discover a security vulnerability (for example, in APK verification, WebView origin isolation, token handling, or `FileProvider` exposure), **please do not open a public issue**.

Instead, report it privately using **GitHub Private Vulnerability Reporting**:
1. Open the repository's **Security** tab.
2. Click **Report a vulnerability**.
3. Include a clear description, affected version, reproduction steps, and potential impact.

You can expect an acknowledgment within a few days and a coordinated fix/release once verified.

## Security Design Summary

- **Network**: Cleartext HTTP is disabled globally. GitHub API tokens are sent only to `https://api.github.com/` and never to release CDNs or GitHub Pages origins.
- **APK Verification**: Optional (on by default) SHA-256 verification against GitHub API digests or release checksum sidecars using constant-time comparison, plus pre-install re-verification on disk and Android's native APK signature check.
- **WebView Isolation**: Local file access, mixed content, automatic popups, and third-party cookies are disabled. The JavaScript print/export bridge checks HTTPS origin trust on every call.
- **Local Storage**: Tokens, downloaded APKs, and the cache database are excluded from Android cloud backups and device-to-device transfers.
