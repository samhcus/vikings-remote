# Verification status

Development record: 2026-12-17 UTC.

- Source implements a TV-hosted companion and iPhone Safari interface.
- The target TV reports AFTKMST12 / SDK25. DIAL wake returned201 and opened the
  native remote API on port8080. That is service reachability, not command proof.
- Java socket tests cover authentication, PIN failures, sessions surviving
  restart, revocation, Origin/Host checks, size bounds and pairing rate limits.
- APK build, actual hardware control, iPhone acceptance and post-reboot behavior
  must be recorded after they are observed. They are not established by this note.
