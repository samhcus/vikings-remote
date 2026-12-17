# Security and boundaries

Report vulnerabilities privately to the repository owner through an existing
private channel. Do not post PINs, cookies, native tokens, signing keys or TV
screenshots containing pairing codes in public issues.

This is a trusted-home-network remote. Its browser hop uses plain HTTP because
an unconfigured LAN TV has no browser-trusted certificate. SameSite/HttpOnly,
strict Origin/Host checks and pairing do not prevent a hostile Wi-Fi peer from
sniffing or changing plain HTTP. Use WPA2/WPA3 on a trusted router. Never expose
port8765 through a router, cloud tunnel, VPS proxy or public Internet.

The native API uses fixed loopback HTTPS, does not follow redirects, and pins
its self-signed certificate’s public key after an on-screen PIN succeeds. A TV public-key
change requires explicit physical reset in the TV app, not automatic acceptance.
The public X-Api-Key protocol constant is not a personal credential.

The app provides only fixed remote actions, not ADB, filesystem or shell access.
Network ADB can be turned off after installing/verifying the app. Its absence is
not proof of the TV firmware's security. Keep vendor updates enabled.

Reset in the TV app revokes paired browsers and native credentials. Each browser
can also forget itself. Restart persistence, revocation and held requests across
reset are security regression cases. Signing keys remain outside Git; updates
must use the same identity. User builds should generate their own signing key.

Actual model compatibility, volume, native keyboard handling, standby wake,
phone home-screen behavior and restart survival need hardware verification;
unit tests alone do not establish those behaviors.

Evening actions use the same paired-session and origin checks. The sleep alarm
receiver and ambient activity are not exported. Timer durations are bounded;
a one-minute duration is supported by the authenticated API for quick checks,
while the phone offers the normal 15/30/60/90-minute choices. Reset and cancel
actions do not require a public shell endpoint. The two additional normal
Android permissions are MODIFY_AUDIO_SETTINGS (quiet volume) and WAKE_LOCK
(a maximum15-second partial lock while the sleep alarm completes). There is no
continuous wake lock or notification-reading permission.

YouTube handoff extracts an11-character video ID from exact YouTube domains and
opens a canonical HTTPS URL explicitly in SmartTube. It does not fetch the
provided URL, follow redirects, accept intent URLs or expose a generic proxy.
