<img src="remote/web/icon.svg" width="64" alt="Raven Remote">

# Raven Remote

A free, open-source iPhone remote for a Fire TV. A small Android companion runs
on the TV and serves the remote to Safari on your home Wi-Fi. No laptop, VPS,
App Store account, subscription, ads, analytics, root, or network ADB is needed
for everyday control.

The phone interface includes a D-pad, OK, Back, Home, Menu, playback, volume,
phone keyboard and app launching for Stremio, YouTube, AirPlay and casting.
The phone’s Apps sheet lists installed TV apps, with search, direct launch,
app settings and Android-confirmed uninstall. Settings opens from the top-right
header button. The navigation pad fits the available space above three matching
four-button rows at the bottom for thumb access: Back/Home/Menu/Keyboard,
Rewind/Pause/Play/Fast-forward, then Volume down/Volume up/Mute/Channels.
Settings contains the Background picker, app management, Screensaver, Quiet mode,
Timer, navigation mode and connection help. Use Settings → Edit layout to
rearrange Navigation, Playback and Volume. Group labels do not enter editing.
The order is saved on that phone. Editing does not send TV commands.
Peer controls share filled rounded rectangles,12px corners,44px minimum targets,
clean outline icons and8px gaps.


When dumbtv home is installed, Home opens it directly; otherwise it uses native Home.
It uses the TV's native PIN-paired remote API rather than developer input control.

The [Raven-TV setup toolkit](https://github.com/samhcus/Raven-TV) owns device
profiles and the optional Kodi guide. The remote remains a separate small app.

<img src="docs/remote.png" width="320" alt="Vikings Remote phone controls, shown in demo state">

*Phone interface shown with demo connection state.*

## TV controls

TV controls run locally without a separate server:

- **Screensaver:** show or close silent local scenery or your selected photo behind a clock.
  Opening it requests playback pause; Back, OK or a direction returns home.
- **Apps:** browse and filter actual installed TV apps on the phone, open them,
  and use each app’s actions for settings or **Uninstall on TV**. Removal still
  requires Android’s TV confirmation. **Get apps** opens the existing Flicky
  store when installed. The TV library remains available too. System apps,
  the remote itself and the launcher are excluded.
- **Power:** a compact header button puts the TV in standby or wakes it while
  its network remains available. The control waits for confirmed TV state;
  sleep and wake requests are explicit, not blind toggles.
  It cannot turn on an unplugged TV or reach a TV that shuts off Wi-Fi.
- **Quiet mode:** caps media volume at 12% without raising an already quiet TV.
  Turning it off restores the saved previous level. It is a volume limit, not
  audio compression or normalization.
- **Sleep timer:** a real TV-owned 15/30/60/90-minute deadline, replaceable and
  cancellable from the phone. It requests pause and sleep when due; future
  deadlines survive restarts, expired deadlines do not put a newly booted TV to sleep.
- **Faster navigation:** Buttons/Touchpad modes, intentional rapid taps without double-tap magnification, and a shortcut to the existing
  Windows/Chrome Cast receiver.



*Phone interface shown with demo state. See verification for device-specific checks.*

## Use it

1. Get the APK from [Releases](https://github.com/samhcus/vikings-remote/releases), or build it yourself. Sideload it
   onto the TV and open **Apps → Remote settings**. Installing is separate from pairing.
2. Open the address shown on the TV in Safari, on the same home Wi-Fi.
3. Tap **Show TV code**. Enter the four digits shown by Fire TV.
4. In Safari, choose **Share → Add to Home Screen**.

Pairing is remembered for 30 days. The TV app starts its small foreground service
after boot. While running, it holds a partial CPU wake lock and a normal Wi-Fi
lock so the phone server can respond with the panel asleep. This uses more
standby power. Startup/listener failures retry with a 1–30 second backoff rather
than stopping the app. These protections cannot override firmware that powers
down networking, a changed IP, router failure or a force-stop. Open the TV app and choose **Forget all paired phones** to revoke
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

## Phone photo backgrounds

On supported Android 7–9 dumbtv installations, open **Settings → Background → Choose photo**. The phone previews a centered 16:9 crop before you tap **Set
background**. It updates the TV Home background and the manual screensaver.
**Use motion** restores the existing local video. The screensaver control is
manual; it does not configure an automatic idle timeout.

On the TV, first open **Apps → Remote settings → Allow photo backgrounds**.
Android storage permission is needed to update dumbtv’s fixed background files;
it is offered only through Android 9. Other launchers and newer scoped-storage
versions are not supported by this feature. Existing wallpaper collections must
be changed to a single wallpaper in the launcher first.

Photos travel directly from the phone to the TV. The browser prepares a JPEG
(up to 3840 × 2160, 6 MiB), and the TV validates and reencodes it to remove
original metadata. Original filenames are not saved. At most one selected
photo is retained locally, including while motion is active; replacement
overwrites it. There is no gallery or photo-download endpoint. HEIC support
depends on the phone browser; choose JPEG or PNG if it cannot open the photo.

## Local motion files

The companion reads optional `background.mp4` and `background.jpg` from its
Android external files folder. The JPEG appears while video prepares and is
used for reduced motion. Video loops silently and its decoder is released
when leaving the screensaver. No artwork is fetched from the Internet by the app.
The bundled Norse picture remains a fallback for installations without local art.

Third-party show/game artwork is not included or relicensed in this repository.
Use artwork you are entitled to display. Outside the explicit phone-photo action, launcher backgrounds remain managed
by the launcher. Original local motion files are preserved.

## Build

No runtime dependencies. JDK17+, Android SDK platform34 and build-tools34.0.0:

```sh
export ANDROID_HOME=/path/to/android-sdk
export REMOTE_KEYSTORE=/private/path/signing.p12
# Supply REMOTE_KEYSTORE_PASS privately in the environment.
./remote/build.sh
```

The build first runs the real socket/session and background-recovery tests, then compiles,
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
  Origin checks, typed POSTs and no CORS block cross-site/rebinding requests.
- A physical TV PIN grants an opaque browser session. Only its hash is stored;
  the native TV token and public-key pin stay in Android-private storage.
- Bounded workers, request sizes and timeouts; pairing rate limit; fixed
  loopback destinations; explicit command/app allowlists. No shell or arbitrary
  file API. Photo uploads use fixed destinations with staged writes and recovery.
- Plain HTTP on trusted home Wi-Fi is an explicit limitation: it is not encrypted
  from the iPhone to the TV. Never port-forward 8765 or use it on untrusted Wi-Fi.
  The native TV hop is separate TLS with trust established on PIN pairing.

Read [SECURITY.md](SECURITY.md). This project does not promise immunity from
attacks and does not alter your streaming backend or website services.

MIT licensed. Protocol reference and license acknowledgment: [remote/NOTICE](remote/NOTICE).


## Live channel picker

On Remote, **Channels** opens Kodi's guide in a sheet. Choose a named channel
with the phone's native select control, read current/next programme details and
press **Watch** to tune. Merely selecting a name does not start playback. The remote has no Now Playing panel or background playback-status polling.
Opening Channels may start Kodi to load its guide. A tune request can take time
to resolve or fail if a source is unavailable.

This optional feature requires Kodi and an installed PVR guide, such as the
[Raven-TV guide](https://github.com/samhcus/Raven-TV). Kodi must allow JSON-RPC
on **loopback only**, port19091. Merge the following into its advancedsettings.xml
while Kodi is closed; preserve other existing settings:

```xml
<advancedsettings>
  <jsonrpc><tcpport>19091</tcpport></jsonrpc>
  <services>
    <esenabled>true</esenabled>
    <esallinterfaces>false</esallinterfaces>
    <webserver>false</webserver>
    <zeroconf>false</zeroconf>
  </services>
</advancedsettings>
```

Do not expose this port on the LAN or enable a Kodi web server for this feature.
The companion uses fixed local methods and current guide IDs, with bounded
responses. Phone endpoints keep PIN pairing, session authorization and same-origin
checks; callers cannot submit stream URLs, JSON-RPC methods or filesystem paths.


The Remote view locks document scrolling only when its content fits. Settings,
dialogs, typing, zoom and real overflow release the lock. The pad resizes above
the fixed button rows rather than creating a blank spacer. Button feedback is
local to the physical press; network replies do not flash other controls. Key,
media, power and typing actions share a bounded ordered queue (eight waiting).
Offline, editing and leaving the page cancel commands not yet sent.


## YouTube searches from the text bar

Open Keyboard and choose **YouTube search**, enter a query and press Search.
This sends a fixed YouTube search intent to the installed F-Droid SmartTube app,
instead of using Fire TV keyboard injection that some third-party apps ignore.
YouTube search is the initial target when SmartTube is available; your explicit
choice is saved on the phone. **TV keyboard** remains available for normal input,
with acknowledgement of the request rather than a claim that every app consumed it.
Searches use the existing bounded command queue. No extra app-usage, accessibility
or keyboard permissions are needed. The native search integration follows
[SmartTube's intent parser](https://github.com/yuliskov/SmartTube/blob/master/common/src/main/java/com/liskovsoft/smartyoutubetv2/common/utils/IntentExtractor.java).
