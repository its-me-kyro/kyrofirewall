# Kyro Firewall 0.2.0

A privacy-focused Android firewall prototype built with Kotlin, Jetpack Compose, Material 3, DataStore, and Android `VpnService`.

## What's new in 0.2.0

- System, Light, and Dark appearance modes.
- App inventory search by app name, package name, or UID.
- Sort app list by name or UID.
- Filter to apps without the Android `INTERNET` permission.
- Option to include disabled apps and system apps.
- Independent per-app Wi-Fi and mobile-data rule lists.
- Network-aware rule selection when the VPN starts.
- Advanced VPN interface IPv4 address setting.
- Import and export settings/rules as JSON.
- Technical information, device network totals since boot, and developer credits.
- Updated launcher icon and GitHub Actions build workflow.

## Important: what the VPN engine actually does

This project is **not yet a full NetGuard replacement**. It uses Android's per-application VPN routing APIs. Applications selected by the active policy are routed into a local TUN interface, and packets read from that interface are discarded. The app does not proxy or forward permitted traffic. This means it can block selected package traffic, but it cannot provide transparent allowed-traffic forwarding or deep packet inspection.

Per-app Wi-Fi and mobile rules are stored separately. The service detects an underlying Wi-Fi or cellular network when it starts and selects that rule set. If the device changes from Wi-Fi to mobile data (or vice versa), stop and start the firewall to apply the other rule set. Seamless network-change reconfiguration is not implemented yet.

## Controls and implementation status

| Feature | Status |
|---|---|
| Per-app Wi-Fi rules | Implemented; selected when service starts on Wi-Fi |
| Per-app mobile-data rules | Implemented; selected when service starts on cellular |
| Blacklist / whitelist modes | Implemented as package routing / bypass rules |
| Sort by name / UID | Implemented |
| Show apps without INTERNET permission | Implemented |
| Show disabled apps | Implemented |
| Show system apps | Implemented |
| System / Light / Dark theme | Implemented |
| JSON import / export | Implemented for rules and preferences |
| Technical information | Implemented |
| Received / sent totals since boot | Implemented using Android TrafficStats counters |
| Custom VPN IPv4 address | Implemented; applies on next VPN start |
| Default Wi-Fi / mobile block preferences | Stored only; not yet applied as global defaults |
| Apply when screen is on | Stored only; screen-state automation not implemented |
| Allow Wi-Fi / mobile when screen is on | Stored only; screen-state automation not implemented |
| Block roaming | Stored only; roaming enforcement not implemented |
| Auto-enable after a delay | Stored only; scheduler not implemented |
| Delay after screen-off | Stored only; screen-state scheduler not implemented |
| Connection / Internet access log | Not implemented |
| Packet inspection / traffic filtering | Not implemented |
| Live network speed | Not implemented |
| PCAP export | Not implemented |
| DNS / hosts filtering | Not implemented |
| SOCKS5 / port forwarding / traffic forwarding | Not implemented |

Settings that are not enforced are labelled in the UI. They are not represented as working firewall protections.

## Build

Requirements:
- JDK 17
- Android SDK Platform 36 and Build Tools 36.0.0
- Gradle 8.13

The repository includes a GitHub Actions workflow that builds `assembleDebug` and uploads the APK as the `kyro-firewall-debug-apk` artifact. On a PC with limited RAM, use GitHub Actions rather than building locally.

## Install and test

1. Build the project using GitHub Actions.
2. Download the `kyro-firewall-debug-apk` artifact from the successful workflow run.
3. Install the APK on a test Android device.
4. Choose apps and set their Wi-Fi and mobile rules separately.
5. Choose Blacklist or Whitelist mode.
6. Start the firewall and approve Android's VPN permission prompt.
7. Test with a non-critical app first. Stop the firewall if connectivity behaves unexpectedly.

Only one Android VPN service can normally be active for a user/profile at a time. Starting Kyro Firewall will conflict with another VPN app.

## Privacy

The source includes no analytics SDK, advertising SDK, account system, remote VPN endpoint, or external IP lookup. Preferences and rules are stored locally with Android DataStore. JSON backups are created only when the user explicitly exports them.

## Credits

Created by **ItsMeKyro** · [GitHub](https://github.com/its-me-kyro).

## License

MIT. See [LICENSE](LICENSE). Android and third-party dependencies remain under their respective licenses.
