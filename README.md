# DroidPulse — Honest Android System Telemetry & Security Manager

DroidPulse is a data-first Android system monitor, permission auditor, and offline package security scanner built with Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore, and Vico charts.

It avoids deceptive "one-click RAM boost" gimmicks and reports real OS telemetry—including transparent fallbacks whenever vendor kernels or SELinux policies restrict `/proc` or `/sys` nodes.

---

## Core Capabilities

- **Live Telemetry Dashboard**:
  - Instant cached initial render (`<500ms`) backed by DataStore, followed by a 2-second live coroutine sampling stream.
  - `/proc/stat` CPU utilization delta (with graceful `UsageStatsManager` / SELinux restriction notice when blocked).
  - Conditional `/sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq` per-core clocks (automatically hidden if unreadable on your OEM).
  - Combined `ActivityManager` + `/proc/meminfo` active/cached/swap RAM breakdown, `StatFs` storage ring, and `TrafficStats` Rx/Tx throughput.
- **Security & Permission Audit**:
  - Enumerates installed packages, extracts signing certificate SHA-256 hashes, checks against an offline pre-populated Room signature database, and flags sideloaded packages requesting high-risk permission combinations.
  - Zero-permission single `.apk` inspection via the Android Storage Access Framework (`OpenDocument`).
  - Direct **Review in Settings** deep-link for every flagged package.
- **Battery, Thermals & Integrity Health**:
  - `BatteryManager` diagnostics + `/sys/class/thermal/thermal_zone*` readings (falling back cleanly to `BatteryManager` temperature if sysfs thermal zones are unavailable).
  - Non-root device integrity signals (`su` path checks, `ro.boot.verifiedbootstate`, Magisk/KernelSU package checks) and uptime.
- **History & Charts**:
  - Compose-native Vico charts plotting CPU/RAM utilization, thermal trends, and network Rx/Tx over `1H`, `6H`, `24H`, and `7D` windows.

---

## OEM Background Survival Setup

Background telemetry in DroidPulse is **opt-in** via the **Background Telemetry** switch on the Dashboard (`MonitorForegroundService` with `foregroundServiceType="dataSync"` + WorkManager periodic safety snapshots).

Because Android OEMs aggressively kill background services, follow these steps for your device if you want continuous background history logging:

1. **Standard Android / Pixel (AOSP)**
   - Open **Settings → Apps → DroidPulse → App battery usage**.
   - Select **Unrestricted**.
2. **Samsung (One UI)**
   - Open **Settings → Apps → DroidPulse → Battery → Unrestricted**.
   - Open **Device Care → Battery → Background usage limits → Never sleeping apps** and add **DroidPulse**.
3. **Xiaomi / Redmi / POCO (MIUI & HyperOS)**
   - Long-press DroidPulse → **App info → Autostart** → Enable.
   - Set **Battery saver** to **No restrictions**.
   - Open Recents, long-press the DroidPulse card, and tap the **Lock** icon.
4. **OnePlus / OPPO / Realme (OxygenOS & ColorOS)**
   - Open **App Info → Battery usage** → Enable **Allow background activity** and **Allow auto launch**.

> **Android 15+ Note**: Android 15 enforces a 6-hour per-24h runtime budget for `dataSync` foreground services while the app stays in the background. `MonitorForegroundService` implements `onTimeout()` to stop cleanly and sync the toggle state whenever that OS limit is reached.

---

## Download APK on GitHub Releases

1. Publish a signed APK release (`app-release.apk`) under your repository's **GitHub → Releases** page (or configure `owner/repo` inside DroidPulse under **Home → GitHub APK & Open Source** or **Settings → GitHub APK**).
2. Inside the app, tap **Check Release** to query the latest release tag and `.apk` asset size via the GitHub Releases API, then tap **Download APK on GitHub** to open the release asset directly in your browser.
3. For security verification, inspect the downloaded `.apk` signing certificate SHA-256 hash offline inside DroidPulse's **Security** screen.

---

## Open Source Licenses

DroidPulse is built on open-source software and typefaces, all viewable interactively inside the app under **Settings → Licenses** (`OpenSourceLicenseCatalog`):

- **Apache License 2.0**: Kotlin Standard Library, Kotlinx Coroutines & Serialization, Jetpack Compose Material 3, AndroidX Core / Activity / Lifecycle / Navigation / Room / DataStore / WorkManager / Credentials, Dagger Hilt, Firebase Android SDKs & Firebase AI On-Device, Google Identity Services (`googleid`), and Vico Compose M3 Charts.
- **SIL Open Font License 1.1**: Bricolage Grotesque, Plus Jakarta Sans, Space Grotesk, Inter, and JetBrains Mono.
- **MIT / EPL 1.0 (Test & Verification)**: Robolectric (MIT) and JUnit 4 (EPL 1.0).

