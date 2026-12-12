# Kyro Firewall

<div align="center">

<img src="https://readme-typing-svg.herokuapp.com?font=JetBrains+Mono&weight=600&size=26&duration=3000&pause=1000&color=7C83FD&center=true&vCenter=true&width=600&lines=Kyro+Firewall;Your+Network%2C+Your+Rules;Privacy-focused+Android+Firewall" alt="Animated Kyro Firewall heading" />

**A privacy-focused Android firewall prototype.**

Control app network access with customizable Wi-Fi and mobile-data rules.

<br/>

[![Release](https://img.shields.io/github/v/release/its-me-kyro/kyrofirewall?style=for-the-badge&color=7c83fd&label=Release)](https://github.com/its-me-kyro/kyrofirewall/releases)
[![License](https://img.shields.io/github/license/its-me-kyro/kyrofirewall?style=for-the-badge&color=blue)](LICENSE)
[![GitHub Stars](https://img.shields.io/github/stars/its-me-kyro/kyrofirewall?style=for-the-badge&color=yellow)](https://github.com/its-me-kyro/kyrofirewall/stargazers)
[![Android](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)

[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Material 3](https://img.shields.io/badge/Material%203-6750A4?style=flat-square&logo=materialdesign&logoColor=white)](https://m3.material.io/)

</div>

---

## About

Kyro Firewall is an Android firewall project built with Kotlin, Jetpack Compose, Material 3, DataStore, and Android `VpnService`.

It provides per-app network rules, separate Wi-Fi and mobile-data policies, appearance customization, and local JSON backup and restore.

<details>
<summary><strong>Release information — v0.2.1</strong></summary>

**Version:** 0.2.1  
**Release type:** Early development  
**Platform:** Android

See the [v0.2.1 release](https://github.com/its-me-kyro/kyrofirewall/releases/tag/v0.2.1).

</details>

## Features

| Feature | Description |
|---|---|
| App-based rules | Manage network access for individual apps |
| Separate network policies | Independent Wi-Fi and mobile-data rules |
| Blacklist / Whitelist | Choose between two rule modes |
| App search | Search by app name, package name, or UID |
| App sorting | Sort by name or UID |
| App filtering | Show apps without the `INTERNET` permission |
| System apps | Option to include system applications |
| Disabled apps | Option to include disabled applications |
| Themes | System, Light, and Dark modes |
| Backup & Restore | Import and export settings and rules as JSON |
| Technical information | View device and network information |

## Screenshots

<div align="center">

### Home

<img src="https://github.com/user-attachments/assets/d13a4bca-2061-48ff-a180-46e00804b8cb" width="280" alt="Kyro Firewall home screen"/>

### App inventory

<img src="https://github.com/user-attachments/assets/54e26309-d1f0-47e5-b5b2-cdd503de6ba7" width="280" alt="App inventory with system apps"/>

<img src="https://github.com/user-attachments/assets/794360d9-fe1f-4bb4-bf1e-9de9c796a975" width="280" alt="App inventory without system apps"/>

### Settings

<img src="https://github.com/user-attachments/assets/84b8c730-554b-4268-b60e-5ba577c9108b" width="280" alt="Kyro Firewall settings"/>

</div>

---

## What's new in v0.2.1

- System, Light, and Dark appearance modes.
- App inventory search by app name, package name, or UID.
- Sort app list by name or UID.
- Filter apps without Android `INTERNET` permission.
- Options to include disabled apps and system apps.
- Independent per-app Wi-Fi and mobile-data rule lists.
- Network-aware rule selection when the VPN starts.
- Advanced VPN interface IPv4 address setting.
- JSON import and export for settings and rules.
- Technical information and device network totals since boot.
- Updated launcher icon.
- GitHub Actions build workflow.

## How it works

### Important: VPN engine limitations

Kyro Firewall is **not yet a full NetGuard replacement**.

It uses Android's per-application VPN routing APIs. Applications selected by the active policy are routed into a local TUN interface, and packets read from that interface are discarded.

The app does not proxy or forward permitted traffic.

This means it can block selected package traffic, but it does not currently provide:

- Transparent allowed-traffic forwarding.
- Deep packet inspection.
- Connection logging.
- Live network speed monitoring.
- DNS or hosts filtering.

### Network rule selection

Wi-Fi and mobile-data rules are stored separately.

When the VPN starts, the service detects the underlying Wi-Fi or cellular network and selects the corresponding rule set.

If the device switches between Wi-Fi and mobile data, stop and restart the firewall to apply the other rule set. Seamless network-change reconfiguration is not implemented yet.

## Implementation status

| Feature | Status |
|---|---|
| Per-app Wi-Fi rules | Implemented |
| Per-app mobile-data rules | Implemented |
| Blacklist / Whitelist modes | Implemented |
| Sort by name / UID | Implemented |
| Show apps without INTERNET permission | Implemented |
| Show disabled apps | Implemented |
| Show system apps | Implemented |
| System / Light / Dark theme | Implemented |
| JSON import / export | Implemented |
| Technical information | Implemented |
| Received / sent totals since boot | Implemented using Android TrafficStats |
| Custom VPN IPv4 address | Implemented; applies on next VPN start |
| Default Wi-Fi / mobile block preferences | Stored only |
| Apply when screen is on | Not implemented |
| Allow Wi-Fi / mobile when screen is on | Not implemented |
| Block roaming | Not implemented |
| Auto-enable after a delay | Not implemented |
| Delay after screen-off | Not implemented |
| Connection / Internet access log | Not implemented |
| Packet inspection / traffic filtering | Not implemented |
| Live network speed | Not implemented |
| PCAP export | Not implemented |
| DNS / hosts filtering | Not implemented |
| SOCKS5 / port forwarding / traffic forwarding | Not implemented |

Settings that are not enforced are labelled in the UI. They should not be treated as working firewall protections.

## Installation

1. Open the [v0.2.1 release](https://github.com/its-me-kyro/kyrofirewall/releases/tag/v0.2.1).
2. Download the APK asset, when available.
3. Install it on your Android device.
4. Open Kyro Firewall.
5. Configure app-specific Wi-Fi and mobile-data rules.
6. Select Blacklist or Whitelist mode.
7. Start the firewall and approve Android's VPN permission prompt.

**Important:** Only one Android VPN service can normally be active for a user/profile at a time. Starting Kyro Firewall will conflict with another VPN app.

Test with a non-critical application first. Stop the firewall if connectivity behaves unexpectedly.

## Build from source

### Requirements

- JDK 17
- Android SDK Platform 36
- Android Build Tools 36.0.0
- Gradle 8.13

### GitHub Actions

The repository includes a GitHub Actions workflow that:

1. Checks out the source code.
2. Sets up Java and Android SDK.
3. Configures Gradle.
4. Builds the debug APK using `assembleDebug`.
5. Uploads the APK as a workflow artifact.

You can download the generated APK from the successful workflow run under **Actions → Artifacts**.

For computers with limited RAM, GitHub Actions is an alternative to building locally.

## Privacy

Kyro Firewall is designed with local data storage in mind.

- No analytics SDK.
- No advertising SDK.
- No account system.
- No remote VPN endpoint.
- No external IP lookup.
- Preferences and rules are stored locally using Android DataStore.
- JSON backups are created only when explicitly exported by the user.

## Credits

Created by **ItsMeKyro**.

[![GitHub](https://img.shields.io/badge/GitHub-its--me--kyro-181717?style=for-the-badge&logo=github)](https://github.com/its-me-kyro)

## License

This project is licensed under the [MIT License](LICENSE).

Android and third-party dependencies remain under their respective licenses.

---

<div align="center">

**Kyro Firewall · v0.2.1**

Made with care by [ItsMeKyro](https://github.com/its-me-kyro).

[Repository](https://github.com/its-me-kyro/kyrofirewall) · [Releases](https://github.com/its-me-kyro/kyrofirewall/releases) · [Issues](https://github.com/its-me-kyro/kyrofirewall/issues)

</div>
