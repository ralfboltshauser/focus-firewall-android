# Architecture — Focus Firewall 3.0

## Scope from first principles

Version 2 has one job: make YouTube and Instagram hostnames fail to resolve while leaving every other hostname alone.

An ordinary Android application cannot edit the hosts file, iptables, or system Private DNS configuration. Android does expose `VpnService` after explicit user consent, so the app uses the narrowest useful VPN: a synthetic DNS route.

No Accessibility service is declared. The app does not observe foreground packages, inspect screen content, invoke Home, suspend applications, or request device-owner privileges.

Primary Android references:

- [Android VPN developer guide](https://developer.android.com/develop/connectivity/vpn)
- [`VpnService` API](https://developer.android.com/reference/android/net/VpnService)
- [`VpnService.Builder` API](https://developer.android.com/reference/android/net/VpnService.Builder)

## DNS-only VPN

The VPN interface owns `10.77.0.2/32`. Android is configured to use `10.77.0.1` as DNS, and only `10.77.0.1/32` is routed into the tunnel. Ordinary TCP, UDP, and QUIC traffic stays on the underlying network.

For each IPv4 UDP DNS query:

1. Parse the IP, UDP, and DNS question.
2. Normalize the queried hostname and compare it with exact DNS-label suffixes.
3. Return `NXDOMAIN` for a YouTube or Instagram suffix.
4. Forward every other query unchanged to the current non-VPN network's DNS server.
5. Return the upstream response with swapped addresses and ports and a recalculated IPv4 checksum.

## Allowed-query reliability

Version 1 kept a single upstream DNS socket selected when the VPN started. That design could become stale after a Wi-Fi/mobile transition, and one slow DNS response delayed every later query.

Version 2 instead:

- discovers a validated non-VPN network for each allowed request;
- creates a fresh VPN-protected UDP socket, preventing stale responses from contaminating later queries;
- handles up to four allowed DNS requests concurrently;
- validates the DNS transaction ID before returning a response;
- limits an upstream wait to two seconds and returns `SERVFAIL` on failure so callers can retry.

The app initially attempted to bind protected sockets explicitly to the selected Android network. API 37 returned `EPERM`; the verified implementation therefore uses the selected network's current DNS address and `VpnService.protect()` for routing outside the VPN. This is recorded rather than hidden because the rejected intermediate implementation would have broken allowed sites.

Strict Android Private DNS hostname mode is a separate encrypted resolver path and cannot be
terminated by this plaintext synthetic DNS server. On a physical Samsung configured with
`dns.google`, the VPN became `PrivateDnsBroken` and allowed names stopped resolving. Private DNS
must therefore be **Off** for this architecture; pretending otherwise would require either letting
encrypted DNS bypass the block rules or intercepting TLS.

## Blocked-attempt feedback

Returning `NXDOMAIN` is the only safe browser-facing response in this architecture. YouTube and
Instagram use HTTPS, so redirecting their names to a local server would produce a certificate
failure unless the app installed a trusted certificate and intercepted encrypted traffic. Focus
Firewall deliberately does neither.

Instead, the packet loop classifies the blocked domain family and posts a separate Android
notification. Each service has a 20-second notification cooldown so the many DNS requests caused
by one page load produce one human-scale prompt. The notification carries only the service family
(`YouTube` or `Instagram`), never persists the hostname, and opens a native reset screen through a
`singleTop` activity intent. All classification and throttling remain on-device.

## Commitment state machine

The firewall separates two facts that are easy to accidentally conflate:

1. whether the DNS tunnel is currently running; and
2. whether the app is allowed to honor an unlock request.

`FocusStateStore` persists absolute wall-clock deadlines for a scheduled or active commitment and
for a completed temporary unlock. `UnlockHold` measures the continuous press against monotonic
elapsed time so wall-clock changes cannot complete it early. `FocusSchedule` owns the commitment
boundary calculations and is unit-tested
for immediate starts, 15-minute delayed starts, one-hour durations, local midnight, date rollover,
and the exact scheduled/locked/expired transitions.

The foreground service is the enforcement point, not the activity:

- a normal running tunnel accepts a temporary-unlock action only after the activity completes a
  continuous 60-second hold;
- releasing, canceling, leaving the button bounds, dismissing the screen, or backgrounding the
  activity resets the in-memory hold to zero;
- a completed hold persists a deadline 15 minutes in the future, closes the tunnel, and keeps the
  foreground service alive;
- at the temporary-unlock deadline the service clears the deadline and re-establishes the tunnel;
- any scheduled or active focus commitment rejects unlock requests, including legacy stop actions;
- a scheduled commitment can be canceled only while its start time is still in the future;
- at the start deadline the service establishes the VPN without requiring the activity to be open;
- at the lock deadline the commitment is cleared but the VPN remains on, returning to the normal
  hold-to-unlock policy;
- an unexpired commitment or temporary-unlock deadline is restored after `BOOT_COMPLETED`.

The status notification mirrors those same states. It never initiates an unlock; during a temporary
unlock it offers only the stricter **Lock again now** action, and it exposes no action during an
active commitment.
Closing and rapidly re-establishing the tunnel uses descriptor ownership checks so a retiring
packet loop cannot close a newer VPN interface.

## Attention Ledger

`FocusStatsStore` keeps aggregate counters and daily buckets in a separate private
`SharedPreferences` file:

- every blocked DNS response increments an exact request counter;
- the same 20-second, per-service limiter used for human-scale notifications determines whether a
  request begins a new detour;
- YouTube and Instagram detours are aggregated separately, but hostnames are never stored;
- tunnel establishment starts a protected-time interval and tunnel closure commits it across local
  calendar-day boundaries;
- a live snapshot adds the current uncommitted interval without writing once per UI tick.

`FocusStatsSnapshot` is the read-only boundary consumed by the activity. Reclaimed time is an
explicit estimate of five minutes per detour. Shield levels advance every 24 protected hours, and a
shield-streak day requires 30 protected minutes. Both rewards derive from tunnel uptime rather than
blocked requests to avoid incentivizing the unwanted behavior.

`FocusWeekChartView` renders seven local-day buckets. The chart and level track are informational,
not decorative animations; progress is linear because it represents elapsed time.

## Presentation layer

The app remains a single native activity without an external UI framework. `MainActivity` builds
the dashboard, blocked interruption, focus setup, temporary-unlock hold, and methodology sheet from
the same explicit dark design tokens. This keeps state rendering close to the enforcement state
machine and avoids a second dependency-driven theme layer.

`ShieldStatusView` draws the protection mark and orbital status arc directly on a canvas. It accepts
the same active, paused, and offline state facts used by the text and controls. `FocusWeekChartView`
and `UnlockProgressView` likewise render from values passed by the activity; none of the custom
visuals owns product state.

The visual rationale and real-device screenshot inventory are in
[visual-redesign.md](visual-redesign.md).

## Persistence and limits

Android's Always-on VPN setting restarts the service after reboot. Lockdown remains off because this app owns only a synthetic DNS route; lockdown would incorrectly prevent unrelated traffic.

An ordinary Android application cannot make itself the final authority over the device owner. The
commitment state machine removes immediate exits from the app and its notification, but Android's
VPN settings, system service controls, reboot behavior, device-owner policy, and uninstall are
outside the app sandbox. That boundary is stated in the UI rather than represented as a tamper-proof
lock.

This design intentionally does not implement a full TCP/IP forwarding stack. Consequently, custom encrypted DNS, hard-coded IP addresses, and DNS-over-TCP fallback are outside version 2's guarantee.
