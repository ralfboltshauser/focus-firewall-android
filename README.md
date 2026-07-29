# Focus Firewall 3.0 — browser-only edition

A small native Android app that blocks YouTube and Instagram domain resolution. Every other hostname is forwarded unchanged.

Version 2 deliberately has:

- no Accessibility service;
- no foreground-app monitoring or native-app closing;
- no TikTok rule;
- no account, analytics, remote VPN server, or browsing history.

The only special access it requests is Android's VPN permission. The VPN captures DNS traffic to its own synthetic resolver, not ordinary web traffic.

## Version 3 visual system

Version 3 rebuilds the entire interface around the **Quiet Monolith** direction: a near-black
canvas, editorial type hierarchy, open space, thin structural lines, a custom protection shield,
and one mint semantic signal reserved for protected or selected state. Amber appears only during a
temporary opening.

The dashboard now answers protection status first, then reveals today’s reclaimed-time estimate,
the seven-day ledger, and focus commitments in that order. Stats methodology moved into a dedicated
sheet. The blocked-site interruption is a calm ten-second reset with a direct route back to the
user’s prior intention.

The research, alternatives, tokens, flow rationale, downloaded reference board, and physical
screenshot QA are recorded in [visual-redesign.md](docs/visual-redesign.md).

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
3. Allow notifications if you want a visible prompt when a distracting site is blocked.
4. Optionally open Android's VPN settings and enable **Always-on VPN**.
5. Leave **Block connections without VPN** off because this is intentionally a DNS-only split-tunnel VPN.

When a YouTube or Instagram DNS request is blocked, Android shows a quiet, rate-limited
notification. Tapping it opens an on-device reset screen with a direct route back to the Home
screen. Repeated DNS lookups from one attempted page load do not create notification spam.

## Attention Ledger

The dashboard separates three kinds of numbers instead of presenting a made-up precision:

- **DNS blocks** are the exact number of blocked DNS requests recorded since version 2.3.
- **Detours** are human-scale interruption events. Repeated requests for the same service inside
  the existing 20-second alert cooldown count as one detour.
- **Reclaimed time** is visibly labeled as an estimate: five minutes per detour. Focus Firewall
  cannot observe how long the user would otherwise have scrolled, so this assumption is deliberately
  simple and disclosed in the UI.
- **Protected time** measures how long the VPN tunnel is active. The seven-day chart, 30-minute/day
  shield streak, and 24-hour shield levels use this value—not blocked traffic—so visiting a blocked
  site cannot farm rewards.

All statistics stay in a separate on-device preferences file. They are not uploaded and contain no
hostnames or browsing history.

## Focus locks and temporary unlocks

While traffic blocking is on, there is no tap-to-stop control. Opening the temporary-unlock screen
requires a continuous 60-second press. A linear progress track shows the exact elapsed fraction;
lifting the finger, moving it outside the button, dismissing the screen, or backgrounding the app
resets progress to zero. Completing the hold turns the VPN off for at most 15 minutes. The foreground
service keeps the deadline and automatically re-establishes the VPN when the window expires; the
user can also choose **Lock again now**.

For a stronger commitment, **Set a focus lock** combines two choices:

- start **Now** or **In 15 min**;
- return unlock controls **1 hour later** or **At midnight**.

A future lock can be canceled before it begins. Once it begins, the app exposes no cancel or
unlock request until the chosen deadline. Reaching that deadline does not silently turn blocking
off: it only restores the ordinary one-minute hold control. Active and scheduled
commitments are stored on-device, and the service restores an unexpired commitment after a normal
boot.

There is no Accessibility setup in version 2. If upgrading from version 1, Android removes the old service because it no longer exists in the APK. If a manufacturer UI retains a stale entry, reboot once or uninstall version 1 before installing version 2.

## Exact blocking scope

Only these suffix families are blocked:

- YouTube: `youtube.com`, `youtu.be`, `youtube-nocookie.com`, `googlevideo.com`, `ytimg.com`, `youtubei.googleapis.com`
- Instagram: `instagram.com`, `cdninstagram.com`, `ig.me`

Matching is on DNS label boundaries, so a hostname such as `notyoutube.com` remains allowed. TikTok, Fast.com, Netflix, and all other domains are not block rules.

## Technical boundaries

- This is DNS filtering, not a full firewall. Software using hard-coded IP addresses or its own encrypted DNS can bypass it.
- Android's strict Private DNS hostname mode is incompatible with the synthetic plaintext resolver. Set Private DNS to **Off** before activating the filter; otherwise allowed names may also stop resolving.
- HTTPS prevents a DNS filter from safely replacing YouTube or Instagram with a custom page inside the browser. The browser may show its normal DNS error; the separate Android notification opens the app's reset screen without installing a certificate or intercepting encrypted traffic.
- Blocking the listed CDN families can also hide an embedded YouTube video or Instagram image inside another website. That is still traffic to the selected service.
- Native apps are not closed or suspended. If installed, they can open, although their normal YouTube/Instagram network names remain unresolved because DNS filtering is device-wide.
- The hold-to-unlock control and focus lock govern this app's own controls. Android VPN settings, system
  service controls, reboot behavior, device-administration tools, and uninstall remain outside an
  ordinary app's authority. The app does not present a shortcut to VPN settings while you are
  trying to unlock.

See [architecture.md](docs/architecture.md) for the implementation and [test-report.md](docs/test-report.md) for exact emulator evidence.
The product-pattern research behind the Attention Ledger is recorded in
[engagement-research.md](docs/engagement-research.md).

## Project layout

- `app/` — the shipping Android app
- `docs/` — architecture and verification report
- `gradle/` — pinned Gradle wrapper
