# 0.2 candidate verification

Candidate source is in PR3 (feature/norse-evenings). It is not the installed
0.1 release until the hardware checks below are completed.

- Java socket/session and new timer/quiet-volume/video-link policies compile
  and pass in CI. The signed Android companion builds successfully.
- The phone Evening tab, timer clock skew/replacement/cancellation, confirmed
  quiet/ambient state, YouTube validation, touchpad gestures/cancellation,
  offline/reconnect and old-APK fallback pass mocked Chromium checks at320px.
- TV installation, native Canvas rendering, actual quiet restoration, real
  YouTube handoff, sleep/wake and reboot persistence remain pending temporary
  installation access. No hardware success for these new features is claimed.
- The original remote stays installed and its paired control endpoint is live.

# 0.1 verified baseline

Checked 2026-12-17 UTC. Hardware: Toshiba AFTKMST12 / Fire OS6.7.1.0 /
Android7.1.2 / SDK25 / ARMv7. APK0.1.0 from source `34b5dcd`.

## Observed

- Public MIT source; no runtime dependencies or cloud control service. Signed
  release APK is 41,769 bytes. [CI 49966813299](https://github.com/samhcus/vikings-remote/actions/runs/49966813299) passed the full build, secret scan,
  real HTTP/session tests and APK signature verification.
- Native Fire TV PIN display and verification passed through the TV-hosted
  companion. A browser session survived signed APK updates and a full TV reboot.
- Companion foreground service started after reboot without manually opening it.
  The saved browser then returned paired:true and successfully sent Home.
- Actual foreground transitions: Stremio, SmartTube and the free AirPlay receiver.
  Home opens dumbtv home directly. D-pad moved focus right and returned left.
  TV speaker volume changed 23 → 22 → 23 and returned to its original value.
- Actual TV server: page/icon200; anonymous controls401; foreign Origin and
  forged Host403. PIN failures, key persistence/revocation, held requests across
  reset, socket shutdown and pairing/size bounds pass the Java regression suite.
- Mobile Chromium at 320px and 390px: wrong PIN, pairing, single-tap command,
  text submission, disabled offline controls and reconnect passed with mocked
  responses. The real TV page also loaded in Chromium. Independent UX review
  found no material blocker; focus transfer after pairing was improved.

## Compatibility decisions

Native pairing requires `com.amazon.storm.lightning.tutorial`; disabling it
breaks the on-screen authentication activity. A DIAL wake on port 8009 starts
the native API on 8080. Older Fire OS has short native credential strings;
length assumptions are not a replacement for testing the protocol.

The native TLS public key is pinned after physical PIN verification. Full-leaf
pinning rejected otherwise-working connections during development. The public
key stayed usable after restart. Legacy native HTTP requests require
`Connection: close`; keep-alive produced control timeouts. No blanket disabling
of TLS identity validation was used as the fix.

SDK25 uses TextUtils.join and the Leanback launcher lookup for the Norse home.
Newer Java APIs and phone-launcher discovery are not interchangeable with those.

## Remaining acceptance boundaries

Actual iPhone Safari pairing, Add to Home Screen, and phone-observed behavior
need the owner's confirmation. Desktop mobile emulation is not that proof.
Keyboard handling inside each TV app, playback seeking, standby wake, endurance
and other TV models remain unverified. A powered-off TV cannot run a web server.

The browser hop is trusted-LAN plain HTTP. It is not safe on hostile Wi-Fi and
must never be exposed through an Internet port-forward or cloud tunnel. GitHub
contains source and release binaries, not TV credentials or signing-key backups.
