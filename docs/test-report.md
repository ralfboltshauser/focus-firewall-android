# End-to-end test report — Focus Firewall 2.0

Date: 2026-07-16

Device: Pixel 8 AVD, Android 17 / API 37, Google Play x86_64 16 KB image

Automation: Agent Device 0.19.3 plus ADB diagnostic reads

## Build verification

```bash
./gradlew clean :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Result: `BUILD SUCCESSFUL`. All unit tests passed and Android lint reported no errors. Domain tests explicitly prove TikTok, Fast.com, Netflix, `notyoutube.com`, and `example.com` are not block matches.

The tested APK was 2,576,461 bytes with SHA-256 `ba6dfe9468226d9b8fe1831a33f499e41b6cf7bc89cf7544cb8827d39740dbfe`. Pulling the installed package produced the identical hash before final browser testing. Generated APKs and emulator captures are intentionally excluded from version control.

## Runtime verification

| Check | Result |
|---|---|
| Minimal UI lists only YouTube and Instagram | Pass |
| APK declares no Accessibility service | Pass; inspected compiled manifest |
| Android enabled/bound Accessibility services after update and reboot | Pass; both empty in `dumpsys accessibility` |
| YouTube website on exact final APK | Pass; `DNS_PROBE_FINISHED_NXDOMAIN` |
| Instagram website on exact final APK | Pass; `DNS_PROBE_FINISHED_NXDOMAIN` |
| TikTok website | Pass; loaded a live TikTok page |
| Fast.com before blocked-site checks | Pass; completed an 82 Mbps test |
| Fast.com after repeated YouTube/Instagram queries | Pass; completed a 75 Mbps test |
| Fast.com on exact final APK | Pass; completed a 73 Mbps test |
| Genuine YouTube native app is not closed | Pass; YouTube remained top-resumed |
| Genuine Instagram native app is not closed | Pass; Instagram remained top-resumed |
| Always-on VPN after cold reboot | Pass; service logged dynamic DNS filter startup |
| Accessibility remains absent after cold reboot | Pass; enabled and bound sets empty |

## Fast.com investigation

The original APK did not reproduce a complete Fast.com failure in the emulator, but its single long-lived upstream DNS socket was vulnerable to stale network state and serialized timeouts.

During the fix, the first dynamic-network implementation failed with `Binding socket to network 100 failed: EPERM`. That intermediate APK was not released. The final implementation removed explicit network binding, retained a fresh protected socket per allowed request, and was tested again. Fast.com completed real speed tests both before and after repeated blocked-domain activity, and no upstream DNS warnings appeared.

## Exact native-app behavior

The genuine installed YouTube package `com.google.android.youtube` and Instagram package `com.instagram.android` were launched through Agent Device. After three seconds, Android reported each package—not Nexus Launcher—as the top-resumed activity. This directly verifies removal of version 1's native-app guard.
