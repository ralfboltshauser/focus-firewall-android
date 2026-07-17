# Focus Firewall 2.0 — browser-only edition

A small native Android app that blocks YouTube and Instagram domain resolution. Every other hostname is forwarded unchanged.

Version 2 deliberately has:

- no Accessibility service;
- no foreground-app monitoring or native-app closing;
- no TikTok rule;
- no account, analytics, remote VPN server, or browsing history.

The only special access it requests is Android's VPN permission. The VPN captures DNS traffic to its own synthetic resolver, not ordinary web traffic.

## Install

Runtime requirement: Android 9 / API 28 or newer.

Build requirements: JDK 17, Android SDK Platform 37, Build Tools 37.0.0, and ADB.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. Build outputs and signing material are intentionally not committed.

On the phone:

1. Open **Focus Firewall** and tap **Start traffic blocking**.
2. Accept Android's VPN prompt.
3. Optionally open **VPN settings** and enable **Always-on VPN**.
4. Leave **Block connections without VPN** off because this is intentionally a DNS-only split-tunnel VPN.

There is no Accessibility setup in version 2. If upgrading from version 1, Android removes the old service because it no longer exists in the APK. If a manufacturer UI retains a stale entry, reboot once or uninstall version 1 before installing version 2.

## Exact blocking scope

Only these suffix families are blocked:

- YouTube: `youtube.com`, `youtu.be`, `youtube-nocookie.com`, `googlevideo.com`, `ytimg.com`, `youtubei.googleapis.com`
- Instagram: `instagram.com`, `cdninstagram.com`, `ig.me`

Matching is on DNS label boundaries, so a hostname such as `notyoutube.com` remains allowed. TikTok, Fast.com, Netflix, and all other domains are not block rules.

## Technical boundaries

- This is DNS filtering, not a full firewall. Software using hard-coded IP addresses or its own encrypted DNS can bypass it.
- Blocking the listed CDN families can also hide an embedded YouTube video or Instagram image inside another website. That is still traffic to the selected service.
- Native apps are not closed or suspended. If installed, they can open, although their normal YouTube/Instagram network names remain unresolved because DNS filtering is device-wide.
- The device owner can stop the VPN or uninstall the app.

See [architecture.md](docs/architecture.md) for the implementation and [test-report.md](docs/test-report.md) for exact emulator evidence.

## Project layout

- `app/` — the shipping Android app
- `docs/` — architecture and verification report
- `gradle/` — pinned Gradle wrapper
