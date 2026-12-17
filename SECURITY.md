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

The app provides fixed remote actions and a bounded photo-background upload,
not ADB, arbitrary filesystem or shell access.
Everyday control does not require network ADB. The owner chooses when to turn
it off; the current instruction is to leave it enabled. Its absence would not
prove the TV firmware's security. Keep vendor updates enabled.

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

## Photo backgrounds

The JPEG POST requires the same exact Origin, Host and paired-session checks,
including authorization before body allocation and again after upload. One
photo body is admitted at a time, with a 6 MiB limit and a 20-second body
deadline. Regular JSON bodies remain limited to 4096 bytes. Session reset
revokes an already accepted, incomplete upload.

The TV checks JPEG framing and decoded dimensions (exact 16:9, at most
3840 × 2160), then decodes and reencodes the image without original metadata.
Only fixed local photo, selection and dumbtv configuration files are written.
Staging and a private journal recover interrupted replacements; the original
motion files are preserved. There are no caller-controlled paths, URLs or
personal-photo GET routes. The most recently selected photo remains on the TV
until replaced, even when motion is restored.

READ_EXTERNAL_STORAGE and WRITE_EXTERNAL_STORAGE, capped at API28, are required
on this older Android model to access dumbtv’s external-files folder. They are
broader OS permissions than the application's fixed-file interface. The feature
is unavailable on newer scoped-storage systems. Uploads use the same trusted-
LAN plain HTTP limitation as remote commands; they do not pass through a VPS.

## Phone app controls and power

The paired Apps endpoints enumerate at most64 launchable, non-system apps.
Each app action revalidates membership in the current installed-app list;
self, the launcher, system/updated-system packages and caller-supplied intents
are excluded. Caller data is only a bounded identifier and one of Open,
Details or Uninstall. Android handles uninstall confirmation on the TV. No
APK-upload endpoint or package-installer privilege is added.

Power requests specify the desired awake/sleep state and wait for the TV's
PowerManager to confirm it. Repeated requests for the current state do not
toggle the TV. An unreachable TV cannot receive a wake request over this HTTP
service. These actions retain the same session, Host and Origin checks.

The owner explicitly requires leaving ADB debugging enabled until they ask
for it to be disabled. This supersedes automatic maintenance-closure plans;
ADB is not used by everyday remote commands.
