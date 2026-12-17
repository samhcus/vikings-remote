# Vikings Remote

Keep the remote free, MIT licensed and local to the TV's trusted home network.
No accounts, ads, analytics, paid dependencies, cloud relay, shell, arbitrary filesystem,
ADB-control or arbitrary proxy endpoints. Preserve the Apple-style phone layout
and raven branding. The authorized photo-background upload may write only its
fixed launcher/photo/config/selection files, with validated reencoded JPEGs,
bounded authenticated requests and crash recovery. Never accept caller paths
or serve personal photos as static assets.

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
installation/maintenance only. The user explicitly requires leaving ADB debugging
enabled until they personally ask for it to be disabled; do not disable it as
a cleanup step.
