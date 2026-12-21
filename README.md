# WINER MikroTik Manager

Native Android companion app for MikroTik RouterOS v6/v7.

## Current prototype
- Kotlin + Jetpack Compose, Material 3
- Android 8.0+ (API 26)
- RouterOS API connection form (API-SSL recommended)
- Initial read-only views for PPP secrets, active PPP sessions, and interfaces

## Build
The GitHub Actions workflow builds a debug APK on every push and can also be started manually. Download the APK from the successful workflow run's Artifacts section.

## Router safety
- Prefer API-SSL (TCP 8729) or connect through a trusted VPN.
- Never expose RouterOS API directly to the public internet.
- Create a dedicated least-privilege RouterOS account for this app.
- Do not disable TLS certificate validation on production networks.

## Limitations
This is an early prototype, not a production-ready management client. RouterOS v6/v7 compatibility and TLS trust behavior require testing against real devices. Legacy challenge-response login, robust API error parsing, write operations, live traffic polling, router profiles, and polished theme switching are not yet implemented.
