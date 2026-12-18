> Current installed version: **0.5.5**. See [fit scrolling and local press feedback](#055-fit-scrolling-and-local-press-feedback) for the latest evidence; older layout sections record superseded iterations.

# 0.2 verification

Hardware: Toshiba AFTKMST12 / Fire OS 6.7.1.0 / Android 7.1.2 / SDK25 / ARMv7.
Checked 2026-12-17 UTC. The Apple-style Remote/More UI replaces the earlier themed Evening candidate.

## Observed on the TV

- Signed companion updates retain the existing browser pairing. The foreground
  service now restarts automatically after a package update without opening setup.
- Quiet mode lowered media volume25% to12%, stayed capped after volume-up, and
  restored the saved25% when disabled. It never raises an already quiet volume.
- A real one-minute alarm reached screen-asleep state and cleared its deadline.
  Fifteen/thirty-minute replacement and cancellation also changed the actual
  stored deadline as expected. Pause was requested; playback pause in every app
  is not independently established by these tests.
- Standby and phone wake changed the actual interactive state false → true.
  Longer standby and current-version reboot checks are recorded separately below.
- YouTube video handoff opened SmartTube's PlaybackActivity. That establishes
  the correct app/intent; it does not prove that a particular stream started.
- Art mode renders local video behind the clock, changes artwork between
  captures, and exits to the themed Home from phone or physical Back/OK.
  A fixed JPEG supplies immediate startup and reduced motion.
- Native app library shows eight installed user apps. The phone shortcut opens
  that activity; the management menu reaches Android's uninstall confirmation.
  Confirmation was cancelled, preserving the app. Flicky's remote-friendly
  catalog loads; a complete store download/install cycle is not claimed here.

## Browser, build and review

- Java HTTP/session tests and timer/volume/URL policies pass in signed Android
  CI. Versioned static asset tests check query paths, MIME, no-store, and retained
  Host checks. GET queries never expose API controls.
- Chromium mocks at320/390px cover Remote/More, confirmed Power state,
  rapid taps, held buttons/release, cancelled touchpad gestures, paired/offline
  states, recovery, timers, quiet mode, YouTube validation and old APK fallback.
  Independent mobile-touch checks observed two commands for two taps and viewport
  scale1. Visible touch targets are at least44px and no horizontal overflow occurs.
- The Apple-style neutral interface has functional labels; help is behind Connection.
  Updated icon is an original monochrome raven mark. Screenshots use demo data.
- Independent security review found no new authorization/SSRF/removal bypass.
  Review corrections include stale timer-dispatch protection and cancelling
  the delayed Home callback if a user navigates away from the wake window.

## Compatibility corrections and limits

On this TV the native power key endpoint failed, and a window flag alone failed
one extended-standby trial. The companion now uses a private Activity and a
user-triggered legacy screen wake lock, released after900ms with a three-second
hard timeout. Standby status checks avoid probing the native remote socket. It needs a running,
network-reachable TV; it cannot boot an unplugged device or revive disabled Wi-Fi.

VideoView produced a black video layer on this Fire OS even though Home played
that same file. TextureView with an owned MediaPlayer, immediate JPEG poster and
lifecycle release fixed the observed rendering. A first successful foreground
transition alone would not have proven video rendering.

Actual iPhone Safari magnification, Add to Home Screen and its cached launch icon
still require physical client confirmation. Browser emulation is not that proof.
Long-term endurance, arbitrary store apps and other TV models are not certified.
No Cync/Google Home bridge, voice assistant or VPS service was added in this pass.

## Startup and motion-background checks

The final personal TV setup supersedes the character-art slideshow with genuine
4K aerial footage, encoded at3840x2160/24fps with smooth fades and no audio. The
90-second loop is25,891,594bytes. Source footage, encoded loop and TV screenshots
remain local-only. The Home and Art mode use local copies; no VPS service was added.

A full reboot retained browser pairing, the exact future timer deadline, quiet
mode and the themed Home. Boot delivery initially waited behind third-party
receivers, and the first native command could precede native API readiness. The
companion now uses a short, higher-priority boot receiver and waits for the
native port within a bounded startup budget. Current runtime source is`a959158`; its signed CI build and full hardware
restart checks are recorded below.

A first extended-standby window-only wake returned409. A later long test was
inconclusive because the TV was already awake at the final observation. These
are not claimed as a successful five-minute unattended wake test. The final
standby fix avoids native socket probes while asleep. In a controlled test the
TV remained asleep at10/20/30/40seconds with status polling active, then the
paired wake command and a subsequent status read both confirmed awake.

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

## Final runtime build

Signed CI [49978887684](https://github.com/samhcus/vikings-remote/actions/runs/49978887684)
passed for runtime source`a959158`. The hardware-tested candidate APK is1934696bytes,
SHA256`9c535f31e97383d6d29574995e2aef973f66bab46867d4af57b48c4fdc41b271`. A fresh full reboot retained
pairing, exact timer deadline and quiet mode; Home was the startup activity and
the first final-build Home command succeeded. Volume returned to its original
level and the test timer was cancelled. No package/setup activity had to be
opened manually after boot.

## Published release and maintenance closure

[Raven Remote0.2.0](https://github.com/samhcus/vikings-remote/releases/tag/v0.2.0)
was built by signed main-branch CI49979819789 from`39b19ee`. Its runtime source
is identical to the tested`a959158` tree. The published APK is1934696bytes,
SHA256`f2e49a94307f535a05a8f40dc092438d703e67a73a571efceac9414a5e78384e`. A read of the TV's
installed APK matched those release bytes exactly. Pairing and Home control
continued after that signed update.

Network ADB was disabled as the last device-maintenance action. A fresh
connection to5555 failed while8765 remained available; the paired status and
native Home command still succeeded. The TV reported awake, quiet mode off and
no test timer remaining. Physical iPhone Safari/home-screen acceptance and
long-term unattended endurance remain separate checks.

## Phone background candidate, 0.3.0

The initial photo-background candidate was prepared on `feature/photo-backgrounds`
before TV installation. The later hardware results below supersede those gates. Signed CI
[49982868506](https://github.com/samhcus/vikings-remote/actions/runs/49982868506)
passed the Java socket, image-policy and transaction checks and built the APK.
The first candidate build exposed an omitted test dependency in the standalone
workflow compile list; that list now includes the photo policy/store tests.

Regression cases cover authorization before body allocation, exact Host and
Origin, 6 MiB limits, MIME enforcement, one upload in flight, ordinary control
during a stalled upload, reset revocation after body acceptance, and no photo
GET route. File tests cover replacement cache invalidation, unrelated launcher
settings, injected partial-commit rollback, process-interruption recovery and
preservation of original motion bytes.

Chromium with mocked TV responses exercised the 320/390px layouts, raster
rejection, centered 16:9 preparation without upscaling, preview/upload byte
identity, explicit Set only, cancel, replacement, motion restore, unavailable
permission, older APK, offline/uncertain upload results and serialized requests.
This does not establish iPhone Safari/HEIC behavior or actual TV file access.

Independent security review found no blocking upload or recovery issue. A
focused independent UX review found a keyboard-focus loss after successful
upload; focus now returns to Choose photo after photo/motion completion.

Initial gates at that stage (resolved by the later hardware checks): install
the stable-signed candidate with ADB temporarily
available, grant storage access, prove actual Home and screensaver photo
replacement/refresh, preserve the foreground app, restore cinematic motion,
and verify restart persistence. The owner now explicitly requires leaving ADB
debugging enabled until they ask for it to be disabled; this supersedes the
earlier automatic closure plan.

## Integrated phone controls candidate

The candidate now replaces the power row with a44px header action and puts
Apps, Keyboard and Photos on the main remote. The YouTube URL form is removed.
The phone app catalog uses installed launchable user apps; app actions are
fixed Open/Details/Uninstall with confirmation on the TV. Explicit power
requests wait for the requested PowerManager state before reporting success.
Signed native CI49984132709 and PR CI49984142103 passed for55536d9.

Chromium checks at320/390/1280px covered power pending/confirmed/409/offline/
unknown state, catalog loading/filter/no results/retry, open/details/uninstall
without optimistic removal, native dialog focus/Escape, old-APK fallback,
Photos entry/picker/preview/explicit upload,401 closing the modal, rapid
navigation and no double-tap magnification. Requests remained serialized.
Screenshots use representative demo apps and connection state. Independent
security review found no blocker in the installed-package or power boundaries.

At that initial check, TV installation was pending. The TV-hosted old remote was reached
and its paired status succeeded; it reports no photo feature. ADB was not
reachable from either WSL or Windows. The owner was asked to enable it; no
ADB setting was changed. Leave debugging enabled until the owner says otherwise.
The source/browser results do not establish native app launch/management,
photo rendering, standby/wake endurance, reboot survival or physical Safari
behavior for this candidate.

## Fire OS storage correction and owner acceptance

Actual TV testing exposed a507 save error: Fire OS25 permits the file writes
but rejects `File.setLastModified` on emulated storage. Diagnostic logs isolated
that call. Runtime230bbec instead writes/fsyncs fixed stage files and, only on
a cache-key collision, waits within a bounded budget for natural write times
to differ. It needs no timestamp-setting permission. The existing private
journal, rollback and metadata-removing JPEG reencode remain. CI49989939113
and the added natural/future-timestamp regressions passed; independent review
found no blocker.

On this Toshiba, the browser picker, preview and explicit Set action changed
the actual Home background. Rapid replacements succeeded; Home and native
screensaver photo rendering were observed after first-frame readiness. An
upload while Stremio was open preserved its foreground activity. Stored
Home/companion JPEGs matched and had no original EXIF. Invalid dimensions
returned413 while preserving the selected revision. A full reboot retained
the photo and browser pairing, started the service and custom Home, and kept
ADB enabled. The owner independently confirmed an iPhone gallery photo
appeared on the TV. Original motion files retained their exact hashes; actual
changing video frames were checked on Home and the native screensaver after
restoration. Synthetic test photos were removed before owner selection.

Installed-app launching reached Stremio; Details opened Fire TV Applications
settings, and Uninstall opened Android's confirmation. Cancelling retained
the test app. Browser Sleep/Wake produced Standby/Connected and Android
PowerManager Asleep/Awake respectively. This is a bounded cycle check, not
a long-term endurance or every-app compatibility claim.

Owner UX refinement: Background and app management belong under More. The
main Remote now contains only core TV controls and Keyboard. Focused320/390px
checks and independent UX review passed for this revised layout.

## Installed More layout

Stable CI[49992858875](https://github.com/samhcus/vikings-remote/actions/runs/49992858875)
passed for0a7902d. Its exact signed APK was installed and read back from the TV:
SHA256 `e8f2ebf9d3fc1dda82562bbc66c872760bfba782aaf9677007181b1fef1a5bf4`.
The live TV-hosted browser confirmed no Photos/Apps utility buttons on Remote,
Keyboard still present, More → Background available, and Browse apps returning
focus correctly. The owner's selected photo and pairing survived the update.
Source documents added after this build do not alter its packaged runtime tree.

No assertion of universal compatibility, long-term standby endurance or owner
approval of every control is made. ADB remains enabled by explicit owner
instruction.


## Compact remote 0.4.0

Signed workflow 50099069202 built source cc67a20. The installed APK has SHA256
`7bd548d1483c99be1e372444ae53c6810aecae52dee68792bbcf603222467e38`
and the same public signing certificate as 0.3.0. Installation preserved pairing
and the background mode/revision. TV-served HTML, CSS and JavaScript bytes match
the signed artifact.

Chromium checks at 320×568 and 390×844 passed layout, Settings, hold-to-edit,
reordering, persistence, button navigation and Background under More. Editing
sent no TV commands. Directional buttons are at least 44px. Independent design
and UX reviews passed after the small-screen target-size fix.

Tests against the actual TV-hosted page passed Settings, editing and navigation
mode. Pressing Down moved the Kodi programme selection. Public screenshots use
synthetic demo state. Physical iPhone Safari acceptance and the final update
restart check are separate gates.

Generic model profiles, the reversible setup CLI and the Kodi guide now belong
to the public Raven-TV repository. Generated playlists, bearer URLs, personal
pictures and VPS configuration are excluded from that public toolkit.


## 0.4.1 availability repair

The owner reported that the remote server disconnected. At the saved TV IP,
remote HTTP, ADB, native remote and casting ports were all unreachable. A bounded
LAN discovery found no other listener on the remote port. This does not establish
whether the TV entered deep standby, changed networks or lost Wi-Fi.

Source inspection found no service-lifetime CPU/Wi-Fi locks, and startup errors
called stopSelf, ending recovery. The update holds a partial CPU lock and normal
Wi-Fi lock while its foreground service runs, releases both on destruction, and
retries startup/listener errors with a bounded delay. Fatal listener errors now
propagate to recovery instead of spinning in accept. An injected listener-loss
regression checks that behavior. Pairing, frontend, photos and ADB settings are
unchanged. Keeping the CPU/network available increases standby power.

Production-signed CI 50136525032 at b38e901 passed the socket/session, timer,
photo, listener-loss, secret and signed-build checks. APK SHA256 is
`95e52d91ebc3e6cc8ea217b19205fada5eb56e730fdd7facaa0c4a57b6a17f73`. Its
signing certificate matches installed 0.4.0 and frontend assets are unchanged.

On the original Toshiba, update installation succeeded and preserved pairing and
background metadata. Android reported both Raven CPU and Wi-Fi locks held. Status
remained reachable and asleep at 0/10/20 seconds, then the paired wake command
confirmed awake. A full OS restart changed the boot ID, auto-started the remote,
retained pairing/background metadata and both locks, and returned to themed Home
with ADB enabled. A native Home command succeeded after boot. Kodi loaded the
saved guide with 46 channels and 46 current titles without a player active. Its
temporary loopback diagnostic listener was then disabled and forwarding removed.

The reported unexpected audio came from an active Kodi live-TV session while
Home was foreground. Kodi was stopped; final media-session checks reported no
active playback, and Home was foreground. No personal photo bytes were accessed.
The automation-only browser session was revoked; owner phone sessions remain.

Physical iPhone acceptance, recovery from an actual router outage, long standby
and 24-hour endurance remain unverified. It cannot serve a phone while firmware
powers networking off,
while unplugged, or after an Android force-stop until the app is opened again.


## 0.5.0 bottom controls, Settings and live channels

Signed CI 50147682029 at ceecd22a987dbc505d5efe92cb39b40caa546dec passed
core/session, timer, photo, Kodi framing/deadline and secret checks. Its production
APK SHA256 is `3fb4cf341a43f29353c4a90ce4136943cef3483112c9313d868b8921fd30bbaf`.
Update installation on the original Toshiba succeeded, preserved pairing and
background metadata, and TV-served HTML/CSS/JS matched all new APK assets.

Mocked Chromium at 390x844 and 320x568 exercised bottom Remote/Settings tabs,
Navigation-last default and saved-order migration, all tools in Settings, plain
noninteractive group labels, Settings-only layout editing with no TV commands,
native select, programme details, explicit Watch and Now Playing. Independent UX
review found no remaining blockers after a total Kodi-reply deadline and neutral
pending-playback status were added. Short viewport retained44px controls without
horizontal overflow. Physical iPhone select presentation remains unverified.

Actual TV endpoints returned46 channels with current programme information and
tuned Cartoon Network. Now Playing reported The Amazing World of Gumball, its
synopsis, UTC programme times, correct channel ID/name and playing state. Invalid
channel IDs were rejected, as was unpaired access to every new endpoint. Polling
is read-only and does not launch Kodi. Its scope is Kodi, not every TV application.
Test playback was stopped and Home requested before the final restart check.

Kodi JSON-RPC is now an optional product integration on fixed loopback19091,
replacing the earlier temporary-diagnostics-only use of that port. No Kodi HTTP
server or VPS relay was added. Browser callers cannot choose RPC methods, paths
or stream URLs. The ephemeral ADB forward is removed after testing; ADB debugging
remains enabled by owner instruction. Final reboot result is recorded separately.


Cold-start refinement: the first after-boot guide request returned a recoverable
503 while Kodi's PVR loaded; the next request returned46 channels. The picker
now retries that read once automatically after750ms while retaining its loading
state. Closing the sheet prevents the retry. Other errors still show the normal
retry action. This changes the frontend cache token to0.5.0-settings2.


Final candidate: signed CI50148740736 source5e38d5cca511fda7cccdb747b061718fc827d02e,
APK SHA256 `d7683840b2adac49d3e1adb56511a7a4ec9257c950902e3f932880f98a051e6c`.
This replaces the earlier in-session0.5.0 artifact above. Installed in place;
final TV-served frontend again matched the APK. The final refinement changes
only frontend/docs; its native source tree is identical to the reboot-tested
ceecd22 build. That full reboot preserved pairing/background metadata, both
standby locks, ADB1 and themed Home, without active playback.

Against the actual TV-hosted page, Chromium390x844 verified every Settings tool,
real native HTML select,46 options, programme details, Watch and Now Playing.
Recorded requests show first channels503, automatic channels200, channel200 and
Now Playing200: no manual retry. The selected programme was The Amazing World of
Gumball on Cartoon Network. Both TCP19091 and UDP9777 were observed bound only
to127.0.0.1, with no matching IPv6 listeners. The permanent loopback integration
is intentional; the maintenance ADB forward was removed.

The browser test was then stopped, Kodi playback explicitly closed, Home settled
in foreground and no active audio/Now Playing remained. The maintenance-only
session/state were revoked/deleted. Owner phone pairing and background choice
were preserved. Physical iPhone Safari presentation and24-hour endurance remain
separate, unverified client/endurance checks.


## 0.5.1 header Settings and media panel

The owner's annotated phone screenshot supersedes the earlier bottom-tab design:
only TV gesture navigation belongs at the bottom. Settings now sits in the header
immediately left of Power; the app tab bar and its reserved padding are removed.
One middle panel contains Now Playing, Channels, playback and volume. Its idle
state is visible. Settings retains all tools and Settings-only layout editing;
editing flattens the groups and Done restores the media wrapper.

Signed CI50155010522/sourcec183cf730ab1224479bd61faa64265c8cd8769e4 passed.
APK SHA256 `55645230bb2e03d6ca56a78e16a217077494e38f3c89a7db6c0fe064d8759025`.
Installed in place on the Toshiba; all TV-served frontend assets matched the APK.
The TV stayed asleep, without audio or reboot; both standby locks and ADB1 were
verified afterward. No pairing reset, TV playback or personal-media access was
needed. Native Java source is unchanged from the previously reboot-tested version.

Mocked390x844/320x568 and independent rendered UX checks passed header placement,
no tab bar, idle/playing panel, channels/Now Playing,44px targets, no overflow,
Settings tools, keyboard and edit/reparent behavior. Physical Safari acceptance
of this arrangement remains owner-side; no new24-hour endurance claim is made.


## 0.5.2 compact Channels button

Owner removed the Now Playing requirement after seeing the panel. The main
remote now has Channels as the fifth playback-row button and volume beneath it.
The expanded status area, idle placeholder and playback-status polling are gone.
Channel details remain inside the chooser. Header Settings, thumb navigation,
Settings tools and explicit layout editing are retained.

Signed CI50157339079/source9e8d4257c8e7256199bf49c7ae698e0399d06046 passed.
APK SHA256 `6c2e7657b44333e2ff2546d617b39b0ad03b904b7dde5051869b1012ed347156`.
Installed in place; TV-served HTML/CSS/JS match the APK. Version0.5.2 and ADB1
verified. Independent390x844/320x568 browser checks passed the one-row Channels
button, native chooser/tuning, Settings/editing, no overflow and44px targets.
The compact media area measured123/115px high, and no Now Playing requests were
observed across a polling interval. Physical Safari remains owner-side.


## 0.5.3 remove residual vertical spacer

The previous panel removal left a capped navigation height and automatic spacer,
so compact controls still sat far from the navigation pad. The navigation group,
its content and touchpad/D-pad now flex into the remaining viewport height.

Root and independent rendered checks at390x844/320x568 measured an8px media-to-pad
gap and12px bottom inset, no scrolling/overflow, and44px-or-larger targets. Root
pad heights were585px and317px. Both navigation modes, Settings and layout
editing/reset/reparenting passed. These are browser viewport measurements, not
physical Safari/safe-area certification.

Signed CI50162042009/sourceefee0825cba5660932dde060a30dda0f69bf19e4 passed.
APK SHA256 `1278823c88f5b4a41acac3170c78ddd7a50d0ecefcc92e66b71dcbe3e07e2e49`.
Installed0.5.3; every TV-served frontend asset matched the APK and ADB1 verified.
The native backend is unchanged. No playback or personal-photo access was needed.


## 0.5.4 compact bottom stack and uniform buttons

The owner clarified that the entire control cluster belongs together at the
bottom; expanding the pad was wrong. Normal pad height is184px,154px on short
screens. Exact rows: Back/Home/Menu/Keyboard; Rewind/Pause/Play/Fast-forward;
Volume-down/Volume-up/Mute-toggle/Channels. All twelve controls share the filled
nav-row style, equal four-column sizing,12px corners,44px height and8px gaps.
Channels is an icon with an accessible label; mute reflects Mute/Unmute state.
No wrapper panel, Now Playing, status polling, bottom tabs or hold editing.

Version3 layout storage installs the requested default once, then preserves
subsequent explicit edits. Settings retains all tools. Root inspected the rendered
390px preview; frontend and independent390x844/320x568 checks passed exact row
order/style,184/154px pad, bottom inset12px, no scroll/overflow, native channels,
keyboard, mute state, migration/edit persistence and zero commands while editing.

Signed CI50164395350/source52107d5d1030270b16dd6f5eb08f630e924b672f passed.
APK SHA256 `4b76bc39c7106a1424dd473ba57de746117261cd3569f612fd7c45b2ce804f82`.
Installed0.5.4; all TV-served frontend assets matched the signed APK, version and
ADB1 verified. Native backend unchanged; physical Safari remains owner-side.


## 0.5.5 fit scrolling and local press feedback

Source debugging found two concrete causes of the reported flashing: temporary
busy state disabled unrelated main controls (disabled opacity), and a second
pressed animation ran when each network response arrived. Main controls now keep
stable appearance during another command. Feedback follows the physical press,
not the reply. Key/media, power and text submissions use a bounded ordered queue
(eight waiting plus one in flight); leaving, offline and editing cancel unsent
work. Text queued behind a slow command retains its contents and success message.
Genuine offline/edit/unsupported disabled states remain.

The latest owner permits a larger pad when it fits. Three uniform button rows
stay bottom-aligned; the pad uses the room above them. Layout/visual-viewport
observers lock HTML/body scrolling only for a fitting Remote view. Settings,
dialogs, typing, zoom and actual overflow release it. Zoom does not resize the
whole layout to the magnified visual viewport. No global touchmove interception.

Implementation and independent Chromium390x844/320x568/320x300 checks passed fit,
real overflow scrolling, Settings/dialog/typing release, simulated zoom guard,
observer stability, delayed450–700ms replies, peer style stability, queue ordering,
bounds, cancellation and text queueing. Root repeated the main smoke against the
actual TV-served assets and production CSP with mocked API responses: fit view
scrolling stayed hidden, overflow auto/visible, pad612/336px, exact row alignment,
only pressed button feedback, five mixed commands ordered and zero browser/CSP
errors. No TV control requests were sent by this intercepted browser test.

Signed CI50168360270/source1fcfa7aa56d69cb2ae5f4a15f1c21ca1d3fa2b53 passed.
APK SHA256 `3b99fc71bc373e84394b91c5c4cad49a0339f0223834791811cacc3ef757c524`.
Installed0.5.5; all TV-served assets matched, version and ADB1 verified. Native
backend unchanged. WebKit test engine is not installed; it was checked but no
new browser/dependencies installed. Physical iPhone scroll/feedback confirmation
was requested and remains separate from Chromium evidence.


## 0.5.6 SmartTube search candidate, not installed

Owner reported generic text injection acknowledged a request but did not search
in the F-Droid SmartTube app. The keyboard form now explicitly targets YouTube
search or TV keyboard; default YouTube when available, remember explicit choice,
and strict capability fallback. Search uses fixed SmartTube package and encoded
https://www.youtube.com/results?search_query=..., matching upstream's
[IntentExtractor](https://github.com/yuliskov/SmartTube/blob/master/common/src/main/java/com/liskovsoft/smartyoutubetv2/common/utils/IntentExtractor.java).
No app-usage/accessibility/IME permissions or generic intent/URL endpoints added.
Acknowledgements say request sent, not that a third-party app consumed text.

Production-signed CI50224361169/source7dd4eb647bfe9ad6bc330b34e4a90cb060dec0b9
passed. APK SHA256 `df43d97f471a007425d0cd1ed4c1b6f16e5f85d26a1d30d2767403366e77333d`.
Unit checks cover fixed host/path, UTF-8/reserved-character encoding, whitespace,
controls and bounds; anonymous route access is rejected. Implementation and
independent mocked browser checks passed target/default/persistence/fallback,
blank validation, queued search, retained TV text and layout regression.

Not installed: remote HTTP returned200, but ADB reported offline and reset a
standard connection handshake before authentication, independent of the ADB
client. The owner was asked for a TV restart without changing debugging. The
last verified setting was1; no disable action occurred. Installation, actual
search-results proof and final0.5.6 full restart/quiet-standby/wake remain pending.
The currently installed version remains0.5.5, which has not received a new full
reboot/endurance qualification in this latest request.
