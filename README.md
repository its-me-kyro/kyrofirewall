# Kyro Firewall (early access project)

A privacy-first Android local VPN filtering project. This repository is an **engineering starter**, not a feature-complete NetGuard replacement.

## What is implemented

- Kotlin + Jetpack Compose + Material 3 application shell.
- Installed application inventory, package names, UID, system/user classification and INTERNET permission indicator.
- Local DataStore persistence for blacklist/whitelist selection and lockdown flag.
- Android `VpnService` consent flow and foreground service notification.
- Local TUN interface with IPv4 and IPv6 default routes.
- Fail-closed packet drop loop: packets entering the interface are discarded; no remote VPN endpoint is contacted.
- Blacklist routing: selected packages are included in the VPN and their traffic is dropped; other packages bypass it.
- Whitelist/lockdown routing: selected exception packages bypass the VPN; other packages are routed into the drop interface.
- Basic Quick Settings tile class (manual tile addition may be required).
- A small unit test for persisted mode enum names.

## Critical behavior and safety note

This implementation uses Android's per-package VPN routing APIs rather than a full TCP/IP forwarding stack. It **does not forward** allowed traffic through a proxy. Apps excluded from the VPN keep their normal direct network access. Apps routed into the VPN are blocked because their packets are dropped. It is therefore a package-level blocking prototype with real blocking behavior, not a transparent traffic-inspection firewall.

The whitelist semantics are implemented as a set of bypass exceptions. The app's own package is also excluded in whitelist/lockdown mode so the control UI remains usable. Android may group packages under shared UIDs, and package visibility / system app behavior varies by OS release and device vendor.

The current service does not implement per-Wi-Fi/mobile rules, screen-state conditions, roaming rules, IP/port rules, TCP/UDP forwarding, connection logs, PCAP, hosts-file DNS filtering, custom DNS, SOCKS5, port forwarding, tethering, multiple Android users, schedules, profiles, traffic statistics, speed measurements, import/export, or a full settings customization panel. These are intentionally marked unsupported rather than simulated.

## Requirements

- Android Studio with Android SDK Platform 36 and Build Tools installed.
- JDK 17.
- Gradle 8.13 (wrapper distribution configured in `gradle/wrapper/gradle-wrapper.properties`).

## Build on Windows

Open the project folder in Android Studio and allow Gradle sync. Then run in Command Prompt:

```bat
gradlew.bat assembleDebug
```

APK output, after a successful build:

```text
app\build\outputs\apk\debug\app-debug.apk
```

The included `gradlew.bat` is a small launcher shim that calls a locally installed Gradle 8.13; it is not the official self-downloading Gradle Wrapper because the wrapper JAR could not be retrieved in this build environment. Install Gradle 8.13 and add it to PATH, or use Android Studio's Gradle integration. The GitHub Actions workflow provisions Gradle 8.13 automatically.

## Run

1. Install the debug APK on a test device.
2. Open Kyro Firewall and select applications (toggle on to block in Blacklist mode, or to add bypass exceptions in Whitelist/Lockdown mode).
3. Choose Blacklist or Whitelist.
4. Press Start firewall and approve Android's VPN consent dialog.
5. Verify the effect using a harmless test app / browser and stop the firewall if connectivity behaves unexpectedly.

Android permits only one active VPN service. Starting this service will conflict with another VPN. Android may revoke VPN consent or terminate a service; the status shown in the app is a persisted service state and should not be treated as a system-verified live health signal.

## Android limitations

- Android generally permits one active VPN service per user/profile.
- `VpnService` routes IP packets through a TUN descriptor; packet forwarding, TCP state handling, UDP relaying, and DNS proxying are separate responsibilities.
- Per-app routing is package-based and shared UID groups can complicate attribution.
- Outgoing packet filtering is the primary model; this is not an inbound LAN firewall.
- Tethering/hotspot traffic visibility varies by Android version and OEM.
- VPN protection during early boot is constrained by Android startup and user-unlock behavior.
- Encrypted DNS (DoH/DoT) prevents reliable hostname-based filtering unless DNS itself is controlled; this build has no DNS filter.
- Work profiles and secondary users have separate app/VPN contexts.
- Android 13+ notification permission and newer foreground-service rules may affect notification behavior.

## Feature verification checklist

| Capability | Status |
|---|---|
| Compose UI and app inventory | Implemented; not device-tested |
| VPN consent and TUN establishment | Implemented in source; not runtime-tested |
| Selected-package blocking (blacklist routing) | Implemented in source; not runtime-tested |
| Whitelist exceptions / lockdown routing | Implemented in source; not runtime-tested |
| Persistent rule storage | Implemented in source; not runtime-tested |
| Quick Settings tile | Source included; not runtime-tested |
| Wi-Fi vs mobile rules | Unsupported |
| Packet forwarding / transparent allow path | Unsupported |
| Per-IP / per-port filtering | Unsupported |
| Traffic logs / PCAP | Unsupported |
| Hosts and DNS blocklists | Unsupported |
| CSV statistics / speeds | Unsupported |
| Profiles / schedules / widgets | Unsupported |
| SOCKS5 / port forwarding / tethering | Unsupported |
| Physical-device and emulator tests | Not run (no Android SDK/emulator available in build environment) |
| APK build | Not run (no Android SDK or Gradle installation available in build environment) |

## Privacy

The project contains no analytics SDK, advertising SDK, account system, external VPN server, or external IP lookup. The app requests package visibility to show installed apps and the INTERNET permission to inspect permission declarations. Rules are stored locally using DataStore. The VPN service discards packets that Android routes into its TUN interface; it does not save packet payloads.

## License

MIT. See [LICENSE](LICENSE). Android and third-party dependencies remain under their respective licenses.
