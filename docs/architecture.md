# Architecture — Focus Firewall 2.0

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

## Persistence and limits

Android's Always-on VPN setting restarts the service after reboot. Lockdown remains off because this app owns only a synthetic DNS route; lockdown would incorrectly prevent unrelated traffic.

This design intentionally does not implement a full TCP/IP forwarding stack. Consequently, custom encrypted DNS, hard-coded IP addresses, and DNS-over-TCP fallback are outside version 2's guarantee.
