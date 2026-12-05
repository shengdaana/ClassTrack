# Security Policy

## Reporting a Vulnerability

If you discover a security issue in ClassTrack (for example, around HTTPS feed fetching, URL validation, redirect handling, CSV parsing, or local storage), please report it responsibly by opening a private security advisory on GitHub at **https://github.com/shengdaana/ClassTrack/security/advisories/new** rather than filing a public issue with exploit details.

Please include:
- A clear description of the issue and the steps to reproduce it
- Any sample CSV input or manifest behavior needed to verify the bug
- The ClassTrack app version and Android version affected

## Security & Privacy Model

- **Zero Telemetry & No Accounts**: ClassTrack stores schedules, assignments, and reminders solely in local device storage (`classtrack.db` and app preferences) with `android:allowBackup="false"`.
- **HTTPS-Only Network Access**: Cleartext HTTP traffic is blocked (`usesCleartextTraffic="false"`). Only `https://` feed links configured by the user are fetched, with strict redirect checks, per-file size caps (2 MB), and bounded row/date-range limits.
- **No Embedded Credentials**: ClassTrack never asks for or stores user passwords or OAuth tokens.
