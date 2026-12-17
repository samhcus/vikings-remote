# Vikings Remote

Keep the remote free, MIT licensed and local to the TV's trusted home network.
No accounts, ads, analytics, paid dependencies, cloud relay, shell, filesystem,
ADB-control or arbitrary proxy endpoints. Preserve the phone layout and Norse theme.

The native Fire TV API is fixed to loopback. Retain PIN pairing, public-key
identity validation, raw-IP Host + exact Origin checks, bounded workers/requests,
hashed browser sessions and revocation of accepted/stalled requests. Pairing
reset must stay off Android's UI thread. Target SDK25 compatibility matters:
plain javac/d8 does not make newer Java library APIs available on old Android.

Never commit signing keys, credentials, cookies, PIN screenshots, APK state or
private evidence. Signing and recovery state belong in ignored .private/.
Use gitleaks on staged content/history before publishing. Pin CI actions, keep
workflow permissions read-only and keep production signing secrets out of forks.

Run the Java socket tests and signed APK build. Prove native API success with
actual foreground/focus/volume changes, not HTTP200 alone. Distinguish Chromium
mock flows, actual TV behavior, actual iPhone Safari and post-reboot persistence.
Do not claim a feature tested on one Fire OS works on every TV. Network ADB is
installation/maintenance only and should be closed after verification.
