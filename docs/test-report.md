# End-to-end test report — Focus Firewall 3.0

Dates: 2026-07-16 — 2026-07-29

Devices:

- Pixel 8 AVD, Android 17 / API 37, Google Play x86_64 16 KB image
- Samsung SM-S938B physical device, Android API 36, mobile data

Automation: Agent Device 0.19.3 plus ADB diagnostic reads and deterministic input

### Version 3.0 physical visual checks

| State | Result |
|---|---|
| Offline dashboard | Pass; offline status, restrained shield, primary activation action, and Today hierarchy render at 1080×2340 |
| Protected dashboard | Pass; semantic mint status, custom shield/check, exact blocked-request status, and unlock request action render without clipping |
| Analytics + commitment | Pass; open three-metric row, seven-day chart, shield progress, methodology action, commitment card, persistence guidance, and privacy boundary render coherently |
| Temporary-unlock sheet | Pass; continuous-hold instruction, 60-second action, progress track, reset copy, and safe dismissal fit without scrolling |
| Focus-lock setup sheet | Pass; both binary choices, consequence preview, lock boundary, commit action, and dismissal fit without scrolling |
| Methodology sheet | Pass; all four measurement rules and primary dismissal fit without scrolling |
| Blocked-site interruption | Pass; custom protection mark, service-specific copy, breathing reset, return action, firewall route, and privacy boundary fit without scrolling |

The design reference board, selected direction, and screenshot-driven iteration notes are recorded
in [visual-redesign.md](visual-redesign.md).

## Build verification

```bash
./gradlew clean :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Result: `BUILD SUCCESSFUL`. All 15 unit tests passed and Android lint reported no errors.
Domain tests explicitly prove TikTok, Fast.com, Netflix, `notyoutube.com`, and `example.com`
are not block matches. Additional tests cover service-family classification, the per-service
20-second notification cooldown, immediate and delayed one-hour commitments, midnight calculation,
exact scheduled/locked/expired time boundaries, the 59.999/60.000-second unlock boundary, release
reset, and the exact 15-minute temporary-unlock cap.

The locally and physically verified 3.0 APK is 2,729,826 bytes with SHA-256
`8938c04e5e4025cd6c6b22a1d6dbd388837af28faf51d403071a1d6940e0ba85`.
Physical installation and artifact-identity checks are recorded separately from build checks so one
cannot be mistaken for the other. Generated APKs and captures are intentionally excluded from
version control.

The final Samsung installation reported `versionCode=6`, `versionName=3.0.0`, and
`lastUpdateTime=2026-07-29 08:39:24`. Pulling the installed base APK produced the same SHA-256 as
the local build. The final handoff left `tun0` active at `10.77.0.2/32`.

## Runtime verification

### Version 2.3 Attention Ledger checks on the physical Samsung

| Check | Result |
|---|---|
| Version 2.3 installed | Pass; Android reports `versionCode=5`, `versionName=2.3.0` |
| Real blocked DNS accounting | Pass; three YouTube-family lookups produced three exact request records |
| Human-scale deduplication | Pass; those three lookups inside one 20-second window produced one detour |
| Service breakdown | Pass; persisted aggregate showed YouTube 1 and Instagram 0 |
| Reclaimed-time boundary | Pass; UI showed `~5 min` for one detour and disclosed the five-minute assumption |
| Dashboard rendering | Pass; Attention Ledger, three metrics, seven-day protected-time chart, shield level, and methodology copy rendered on the physical display |
| Protected-time source | Pass; `protection_started_at` was created only after `tun0` was established |
| Privacy boundary | Pass; private aggregate preferences contain counts and dates, not queried hostnames |

### Version 2.2 hold-to-unlock checks on the physical Samsung

| Check | Result |
|---|---|
| Version 2.2 installed | Pass; Android reports `versionCode=4`, `versionName=2.2.0` |
| Temporary-unlock screen | Pass; exact one-minute instruction, hold button, progress track, reset label, and 15-minute boundary visible |
| Early release | Pass; a 3-second physical press returned to `0%` and `1:00`; `tun0` remained active |
| Continuous full-minute hold | Pass; a 61-second physical press completed and closed `tun0` |
| Temporary deadline persistence | Pass; `temporary_bypass_until` was stored while the service remained foreground |
| Notification boundary | Pass; notification states the automatic return time and exposes only **Lock again now** |
| Early re-lock | Pass; pressing the real notification action cleared the deadline and recreated `tun0` |
| Automatic deadline re-lock | Pass; a compressed persisted-deadline probe observed foreground service + absent `tun0` before expiry, then empty temporary state + recreated `tun0` after expiry without another touch |
| Process-restoration path | Pass; opening the activity with a future persisted deadline restored the foreground service without prematurely re-locking |

### Version 2.0 physical-device baseline

| Check | Result |
|---|---|
| VPN established on the physical device | Pass; Android reported a connected, validated `tun0` VPN owned by Focus Firewall |
| Allowed DNS while filter is active | Pass; `example.com` resolved and returned an ICMP response |
| Fresh YouTube-family DNS request | Pass; returned no hostname and logged `Blocked YouTube DNS query` |
| Blocked-attempt notification | Pass; title `YouTube is blocked`, reset copy, high-importance silent channel |
| Notification deep link | Pass; opened the native `YouTube can wait.` screen on the exact installed APK |
| Reset-screen content | Pass; blocked state, privacy boundary, reset prompt, and both actions visible without scrolling |
| **View firewall** action | Pass; returned to the live dashboard and showed one blocked DNS request |
| **Back to Home** action | Pass; returned to Samsung's launcher while the VPN service remained independent |
| Installed artifact identity | Pass; pulled 2.0 APK matched SHA-256 `b86cbb3e9f8c0bafb897edacd74a3930f9a5606917960a5a072ff652f244f4b4` |

The phone initially used strict Private DNS hostname mode with `dns.google`. That encrypted DNS
mode bypassed the UDP packet loop and caused allowed names to fail while the synthetic DNS VPN was
active. Private DNS was set to **Off** before the successful checks above; the incompatibility is
now recorded in the README rather than hidden.

### Android 17 emulator baseline

| Check | Result |
|---|---|
| Minimal UI lists only YouTube and Instagram | Pass |
| APK declares no Accessibility service | Pass; inspected compiled manifest |
| Android enabled/bound Accessibility services after update and reboot | Pass; both empty in `dumpsys accessibility` |
| YouTube website on the 2026-07-16 baseline APK | Pass; `DNS_PROBE_FINISHED_NXDOMAIN` |
| Instagram website on the 2026-07-16 baseline APK | Pass; `DNS_PROBE_FINISHED_NXDOMAIN` |
| TikTok website | Pass; loaded a live TikTok page |
| Fast.com before blocked-site checks | Pass; completed an 82 Mbps test |
| Fast.com after repeated YouTube/Instagram queries | Pass; completed a 75 Mbps test |
| Fast.com on the 2026-07-16 baseline APK | Pass; completed a 73 Mbps test |
| Genuine YouTube native app is not closed | Pass; YouTube remained top-resumed |
| Genuine Instagram native app is not closed | Pass; Instagram remained top-resumed |
| Always-on VPN after cold reboot | Pass; service logged dynamic DNS filter startup |
| Accessibility remains absent after cold reboot | Pass; enabled and bound sets empty |

## Fast.com investigation

The original APK did not reproduce a complete Fast.com failure in the emulator, but its single long-lived upstream DNS socket was vulnerable to stale network state and serialized timeouts.

During the fix, the first dynamic-network implementation failed with `Binding socket to network 100 failed: EPERM`. That intermediate APK was not released. The final implementation removed explicit network binding, retained a fresh protected socket per allowed request, and was tested again. Fast.com completed real speed tests both before and after repeated blocked-domain activity, and no upstream DNS warnings appeared.

## Exact native-app behavior

The genuine installed YouTube package `com.google.android.youtube` and Instagram package `com.instagram.android` were launched through Agent Device. After three seconds, Android reported each package—not Nexus Launcher—as the top-resumed activity. This directly verifies removal of version 1's native-app guard.
