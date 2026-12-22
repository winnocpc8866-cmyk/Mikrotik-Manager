# WINER MikroTik Manager

Native Android companion app for MikroTik RouterOS v6/v7, written in Kotlin with Jetpack Compose and Material 3.

## Login page (WinBox-style)
- **Login**: address, port, login, password, Secure (API-SSL) toggle. Port 8729 for API-SSL, 8728 for plain API.
- **Saved**: routers saved on this device. Tap one to connect (if its password was saved) or to fill the form. Remove entries with the bin icon. Saved data is encrypted with the Android Keystore.
- **Discovered**: listens for MikroTik neighbor broadcasts (MNDP, UDP 5678) on the local Wi-Fi and lists routers with identity, board, version and MAC. Tap one to fill the Login form.

## Connection behavior
- RouterOS v6.43+ and v7: plain `/login`.
- RouterOS older than v6.43: MD5 challenge-response login.
- API-SSL certificates are pinned on first connection (trust on first use). If the certificate later differs, the app refuses to connect and explains why. Delete the saved profile after an intentional router reset.

## Permissions (RouterOS group policy)
- The app reads the logged-in account's group policy when it connects.
- **write** in the policy: full access. Secrets can be created, edited, enabled, disabled and deleted. Active sessions can be disconnected. Interfaces can be enabled and disabled.
- **no write** (read-only account): every list and live traffic graph is visible, but all controls are disabled and a banner explains why.
- If the policy cannot be read, the account is treated as read-only.

## Dashboard
- **PPP Secrets**: searchable list with an on/off switch per secret, a details sheet for edit and create, and delete with confirmation. Refreshes every 10 seconds.
- **Active**: live PPP sessions, refreshed every 2 seconds, with a disconnect action.
- **Interfaces**: live interface status and an enable/disable switch. Tap an interface for live download and upload rates, refreshed every second.

## Current state
- Login page with Login, Saved and Discovered tabs.
- Permission-aware dashboard (see above) for RouterOS v6 and v7.
- Not yet implemented: `/listen`-based push updates (the app polls instead), router profile editing, and PPP profile and queue management.

## Build
The GitHub Actions workflow builds a debug APK on every push to `main` and can also be started manually. Download the APK from the successful workflow run's Artifacts section.

## Router safety
- Prefer API-SSL (TCP 8729). Plain API (8728) sends the password unencrypted.
- Create a dedicated least-privilege RouterOS user for this app and restrict the `api-ssl` service to the app's source addresses where possible (`/ip service set api-ssl address=...`).
- Do not disable certificate pinning or TLS checks on production networks.

## Testing notes
The MNDP field numbers and the legacy login path were written from protocol references and must be verified against real devices running v6 and v7.
