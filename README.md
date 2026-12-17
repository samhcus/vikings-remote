# Vikings Remote

A free, open-source iPhone remote for a Fire TV. A small Android companion runs
on the TV and serves the remote to Safari on your home Wi-Fi. No laptop, VPS,
App Store account, subscription, ads, analytics, root, or network ADB is needed
for everyday control.

The phone interface includes a D-pad, OK, Back, Home, Menu, playback, volume,
phone keyboard and shortcuts for Stremio, SmartTube, AirPlay and the TV home.
When dumbtv home is installed, Home opens it directly; otherwise it uses native Home.
It uses the TV's native PIN-paired remote API rather than developer input control.

<img src="docs/remote.png" width="320" alt="Vikings Remote phone controls, shown in demo state">

*Phone interface shown with demo connection state.*

## Evening, on the TV

The 0.2 candidate adds a small home-cinema experience with no new server:

- **The fjord:** the Norse artwork, a slowly moving aurora and a large local clock.
  Opening it requests playback pause; Back, OK or a direction returns home.
- **Quiet mode:** caps media volume at 12% without raising an already quiet TV.
  Turning it off restores the saved previous level. It is a volume limit, not
  audio compression or normalization.
- **Sleep timer:** a real TV-owned 15/30/60/90-minute deadline, replaceable and
  cancellable from the phone. It requests pause and sleep when due; future
  deadlines survive restarts, expired deadlines do not put a newly booted TV to sleep.
- **YouTube handoff:** paste a YouTube video link and open it in the existing
  SmartTube app. Tracking/redirect parameters are discarded; arbitrary websites
  are never fetched or proxied by the companion.
- **Faster navigation:** Buttons/Touchpad modes and a shortcut to the existing
  Windows/Chrome Cast receiver.

<img src="docs/evening.png" width="280" alt="Evening controls shown with demo state">

*Candidate interface in demo state. See verification for build and hardware gates.*

## Use it

1. Get the APK from [Releases](https://github.com/samhcus/vikings-remote/releases), or build it yourself. Sideload it
   onto the TV and open **Vikings Remote**. Installing is separate from pairing.
2. Open the address shown on the TV in Safari, on the same home Wi-Fi.
3. Tap **Show TV code**. Enter the four digits shown by Fire TV.
4. In Safari, choose **Share → Add to Home Screen**.

Pairing is remembered for 30 days. The TV app starts its small foreground service
after boot. Open the TV app and choose **Forget all paired phones** to revoke
browser access. Reinstalling without preserving the app's signing key also
requires pairing again. Use a router DHCP reservation to keep the TV's IP stable.

**Compatibility:** built for an Android-based Toshiba AFTKMST12 / Fire OS 6,
Android 7.1 / SDK25, and the local Fire TV remote API. Other models and Vega OS
are not claimed compatible. See [verification](docs/verification.md) for the
current distinction between build checks and actual TV/iPhone tests.

Volume, typing and wake behavior depend on the TV/app. A fully powered-off TV
cannot run this server; use the physical remote if standby disconnects Wi-Fi.
The native API may not support every control on older firmware. Force-stopping
the companion stops its server; open Vikings Remote on the TV to start it again.

## Build

No runtime dependencies. JDK17+, Android SDK platform34 and build-tools34.0.0:

```sh
export ANDROID_HOME=/path/to/android-sdk
export REMOTE_KEYSTORE=/private/path/signing.p12
# Supply REMOTE_KEYSTORE_PASS privately in the environment.
./remote/build.sh
```

The build first runs the real socket/session security tests, then compiles,
signs, verifies and hashes `remote/build/vikings-remote.apk`. Keep the signing
identity private and stable for updates. CI uses repo secrets
`REMOTE_KEYSTORE_B64` (base64 PKCS12) and `REMOTE_KEYSTORE_PASS`. Pull requests
receive a disposable test signing key and never receive production signing
secrets. CI actions are pinned; workflow permissions are read-only.

## Architecture and security

```mermaid
flowchart LR
  Safari[iPhone Safari] -->|Home LAN HTTP / paired browser cookie| Companion[TV companion :8765]
  Companion -->|Loopback TLS / pinned public key / native token| FireTV[Fire TV remote API :8080]
```

- Only private/loopback client addresses are accepted. Raw-IP Host and exact
  Origin checks, JSON-only POSTs and no CORS block cross-site/rebinding requests.
- A physical TV PIN grants an opaque browser session. Only its hash is stored;
  the native TV token and public-key pin stay in Android-private storage.
- Bounded workers, request sizes and timeouts; pairing rate limit; fixed
  loopback destinations; explicit command/app allowlists. No shell or file API.
- Plain HTTP on trusted home Wi-Fi is an explicit limitation: it is not encrypted
  from the iPhone to the TV. Never port-forward 8765 or use it on untrusted Wi-Fi.
  The native TV hop is separate TLS with trust established on PIN pairing.

Read [SECURITY.md](SECURITY.md). This project does not promise immunity from
attacks and does not alter your streaming backend, launcher or website services.

MIT licensed. Protocol reference and license acknowledgment: [remote/NOTICE](remote/NOTICE).
