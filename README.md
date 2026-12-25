# Active Directory Manager Lite

> Lightweight Android client for Active Directory user and group management over LDAP.

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![API](https://img.shields.io/badge/API-28%2B-brightgreen.svg)](https://developer.android.com/about/versions/pie)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-7F52FF.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4.svg)](https://developer.android.com/jetpack/compose)

---

## Overview

ADM Lite is a native Android application for IT administrators who need to manage Active Directory users and groups on the go. Connect to one or more AD servers, search users, change passwords, modify group memberships, rename accounts, and toggle account states — all from a clean Material 3 interface.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/light-servers.png" width="200" alt="Servers"><br>Servers</td>
    <td align="center"><img src="docs/screenshots/light-users.png" width="200" alt="Users"><br>Users</td>
    <td align="center"><img src="docs/screenshots/light-card.png" width="200" alt="User card"><br>User card</td>
    <td align="center"><img src="docs/screenshots/light-groups.png" width="200" alt="Groups"><br>Groups</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/dark-connect.png" width="200" alt="Connect"><br>Connect</td>
    <td align="center"><img src="docs/screenshots/dark-editor.png" width="200" alt="Server editor"><br>Server editor</td>
    <td align="center"><img src="docs/screenshots/dark-users.png" width="200" alt="Users, dark theme"><br>Users, dark theme</td>
    <td align="center"><img src="docs/screenshots/dark-settings.png" width="200" alt="Settings"><br>Settings</td>
  </tr>
</table>

## Features

### Server Management
- **Multi-server support** — add, edit, and switch between multiple AD servers
- **TLS flexibility** — LDAPS, START TLS, or plain LDAP connections
- **Credential storage** — passwords encrypted with Android Keystore (AES-256-GCM)
- **Custom CA certificates** — import your organization's root CA for internal PKI
- **Trust-all mode** — skip certificate validation for lab/dev environments (with security warning)

### User Operations
- **Search users** — by `sAMAccountName`, `displayName`, `mail`, `userPrincipalName`, or UPN with paged results
- **Change password** — with secure channel enforcement (configurable)
- **Modify group membership** — add or remove users from AD groups
- **Rename users** — updates `givenName`, `sn`, `displayName` and renames CN/DN. `sAMAccountName` and UPN are unchanged
- **Toggle account state** — enable or disable user accounts
- **Unlock account** — reset `lockoutTime` and `badPwdCount`
- **Account properties** — force password change, password never expires
- **Reset password** — admin reset over a secure channel

### Group Operations
- **Search groups** — by `cn` or `displayName` with paged results
- **Modify group membership** — add or remove the user from selected groups

### Settings & Data
- **Secure channel enforcement** — require TLS for password change operations
- **Connection timeouts** — configurable connect and response timeouts
- **Data export/import** — backup and restore server configurations as JSON
- **Update check** — looks for a new release on GitHub once a day or on request, and offers to download it

## Architecture

```
com.adm.lite/
├── AdmApplication.kt          # Application entry point
├── MainActivity.kt            # Single-activity host
├── data/
│   ├── crypto/                # Android Keystore credential encryption
│   ├── db/                    # Room database (server persistence)
│   ├── prefs/                 # DataStore preferences (app settings)
│   ├── repo/                  # Server repository (data layer)
│   └── update/                # Update check against GitHub Releases
├── di/                        # Manual dependency injection
├── ldap/
│   ├── AdAttributeCodec.kt    # AD attribute encoding (unicodePwd)
│   ├── LdapConnectionFactory.kt  # TLS/plain connection builder
│   ├── LdapErrorMapper.kt     # LDAP error → user-friendly messages
│   ├── LdapSession.kt         # Connection lifecycle management
│   └── ops/                   # Use case implementations
│       ├── AccountPropertiesImpl.kt
│       ├── ChangePasswordImpl.kt
│       ├── ModifyGroupsImpl.kt
│       ├── EditNameImpl.kt
│       ├── SearchGroupsImpl.kt
│       ├── SearchUsersImpl.kt
│       ├── ToggleAccountEnabledImpl.kt
│       ├── UnlockAccountImpl.kt
│       └── UseCases.kt        # Use case interfaces + domain models
├── model/                     # Domain models (AdServer, AdUser, AdGroup, etc.)
└── ui/
    ├── actions/               # User action dialogs (password, groups, rename)
    ├── common/                # Shared components (cards, fields, labels)
    ├── connect/               # Login/connection screen
    ├── nav/                   # Navigation graph
    ├── servers/               # Server list + editor
    ├── settings/              # App settings
    ├── theme/                 # Material 3 theme
    ├── update/                # Update dialog
    └── users/                 # User list + search
```

### Design Decisions

- **Manual DI** — no Hilt/Dagger; `AppContainer` wires dependencies at startup for simplicity
- **Use-case pattern** — each LDAP operation is a standalone use case behind an interface, enabling testability
- **AdError with enum Kind** — covers auth, timeout, TLS, and server errors with structured data
- **Room for persistence** — server configurations survive app restarts
- **DataStore for preferences** — lightweight settings storage replacing SharedPreferences

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Kotlin 2.4.20 |
| UI | Jetpack Compose (BOM 2026.12) + Material 3 Expressive 1.5 |
| Navigation | Navigation Compose 2.10.2 |
| Database | Room 2.8.5 |
| Preferences | DataStore 1.3.0 |
| LDAP | UnboundID LDAP SDK 7.0.7 |
| Crypto | Android Keystore (AES-256-GCM) |
| Concurrency | Kotlin Coroutines 1.11.0 |
| Testing | JUnit 4 + Robolectric 4.17 |
| Build | Gradle Kotlin DSL + KSP |

## Requirements

- **Android 9.0+** (API level 28)
- **Target SDK 37**
- **JDK 17+** (build toolchain)
- Network access to your Active Directory server

## Getting Started

### Prerequisites

- Android Studio Ladybug (2024.2+) or later
- JDK 17+

### Build

```bash
# Clone the repository
git clone https://github.com/aleks-spv/ad_manager_lite.git
cd ad_manager_lite

# Debug build
./gradlew assembleDebug

# Release build (unsigned; releases are signed on GitHub)
./gradlew assembleRelease
```

Без локального JDK/SDK (нужен только Docker):

```bash
./build-env/build.sh    # APK
./build-env/test.sh     # unit-тесты
./build-env/lint.sh     # Android lint
```

### Install

Download the APK from the [latest release](https://github.com/aleks-spv/ad_manager_lite/releases/latest). Every release since 1.1.1 is signed with the same key; SHA-256 of the certificate:

```
83:F2:6E:17:33:D1:AA:AD:D9:5B:BB:2B:88:7A:25:A4:E5:23:5D:00:40:9D:56:FE:5D:63:AC:C3:7E:13:30:22
```

Version 1.1.0 and older were debug builds with another signature, so Android cannot update them in place: export your servers in Settings, uninstall the old app, install the new one and import them. Passwords are not exported.

A local debug build is installed with `adb install app/build/outputs/apk/debug/app-debug.apk`.

### Release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` and push to `main`
2. Tag the commit; the message becomes the release notes and is shown in the app:

```bash
git tag -a v1.2 -m "What changed"
git push origin v1.2
```

GitHub Actions then runs tests and lint, builds and signs the APK, checks its certificate, runs it on an emulator, and publishes the release only if everything passed.

## Configuration

### Connecting to Active Directory

1. Open the app and tap **Add Server**
2. Enter your AD server details:
   - **Name** — display name for this server
   - **Host** — hostname or IP (e.g., `dc01.example.com`)
   - **TLS Mode** — LDAPS / StartTLS / LDAP (plain)
   - **Port** — filled in by the TLS mode: `636` (LDAPS) or `389` (StartTLS, plain); the Global Catalog ports are in the list
   - **Base DN** — search base (e.g., `DC=example,DC=com`)
   - **Login** — admin account (e.g., `admin@example.com`, `EXAMPLE\admin` or a full DN)
   - **Password** — asked only if "Remember password" is on; encrypted with Android Keystore

3. Tap **Save**, open the server and tap **Connect**

### Security Settings

| Setting | Default | Description |
|---------|---------|-------------|
| Require secure channel for password | **On** | Block password changes over unencrypted connections |
| Trust all certificates | **Off** | Skip TLS certificate validation (use only in lab environments) |
| Company CA certificate | Empty | Your organization's root CA for internal PKI: pick a file (PEM or DER) or paste the PEM |

> **Note:** Even with "Require secure channel" disabled, Active Directory itself will refuse `unicodePwd` writes over unencrypted connections (except AD LDS with specific configuration).

## Permissions

| Permission | Purpose |
|------------|---------|
| `INTERNET` | LDAP connection to AD servers, update check on GitHub |

## Testing

```bash
./gradlew testDebugUnitTest   # или ./build-env/test.sh
./gradlew lintDebug           # или ./build-env/lint.sh
```

The test suite covers:
- LDAP use cases (search, password change, rename, groups, account properties, unlock, toggle)
- Security policy: secure-channel enforcement and export/import of credentials
- Domain model validators, error mapping, Room DAO, settings store
- Android Keystore credential codec (Robolectric)
- Screens and navigation, update check

Before a release is published, its signed APK is also started on an emulator, see `.github/smoke.py`.

## Export / Import

Backup your server configurations via **Settings → Export**. The exported JSON file can be restored on the same or another device via **Settings → Import**. Passwords are never included in the export.

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/my-feature`)
3. Commit your changes (`git commit -m 'Add my feature'`)
4. Push to the branch (`git push origin feature/my-feature`)
5. Open a Pull Request

### Code Style

- Kotlin coding conventions
- Compose best practices (state hoisting, preview functions)
- Each use case gets its own file under `ldap/ops/`
- Tests for every use case and validator

## Security

- Passwords are encrypted at rest using **AES-256-GCM** via Android Keystore
- Credentials never leave the device
- TLS certificate validation is enforced by default
- No analytics or telemetry. Besides LDAP the app only asks the GitHub API for its latest release, once a day or on request; nothing about you or your servers is sent

### Security considerations

- **TLS** — LDAPS and START TLS validate the certificate chain against system CAs (or a custom CA PEM) and the server hostname via `HostNameSSLSocketVerifier`. Hostname verification is only disabled when *Trust all certificates* is explicitly enabled in Settings.
- **Custom CA PEM** — every certificate in the PEM is loaded, so a chain can be pasted as-is. A malformed PEM surfaces as an `AdError.Kind.TLS` error instead of a crash.
- **Plain LDAP** — `PLAIN` mode sends the bind password in clear text. The editor and the connect screen show a warning. *Require secure channel for password change* (on by default) refuses password operations over `PLAIN`.
- **LDAP filters** — all filters are built with `Filter.create*` factories; user input is never concatenated into filter strings.
- **Credentials** — stored encrypted in DataStore via Android Keystore, never included in export/import JSON. A corrupted or undecryptable record is discarded and the password must be re-entered.
- **Errors** — LDAP failures are mapped through `LdapErrorMapper` to a closed set of `AdError.Kind` values.

### Known limitations

- No certificate pinning — trust anchors are system CAs or a user-supplied CA.
- *Trust all certificates* disables both chain and hostname verification; lab use only.
- Rename updates `givenName`, `sn`, `displayName` and the CN/DN. `sAMAccountName` and `userPrincipalName` are intentionally never rewritten, so UPN-based logins keep working.
- One active directory session at a time; the last bind credentials are cached in memory for transparent reconnection.
- No MFA, no client-certificate authentication, no SASL/GSSAPI (Kerberos) bind.
- Directory-level delegation/rights are not modelled — an operation can fail with `INSUFFICIENT_RIGHTS` at any time.

See [SECURITY.md](SECURITY.md) for the threat model and the security policy.

## License

```
Copyright 2026 Alexandr

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
