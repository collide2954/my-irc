# MyIRC

A fast, modern IRC client for Android (Kotlin + Jetpack Compose, Material 3).

**Features:** multiple networks · TLS · IRCv3 (CAP, SASL PLAIN, server-time, multi-prefix, echo-message) · auto-reconnect with backoff · persistent scrollback · aliases · auto-away · WHOIS card · channel modes & ban lists · link previews (opt-in) · backup/restore · channel detach · search with jump-to-result · foreground service · mention/PM notifications with inline reply · mIRC colours · link detection · nick & command completion · member list · channel browser · cozy/compact layouts · light/dark/AMOLED/dynamic themes · `irc://` links · tablet split view.

## CI
Every push runs the tests and uploads debug and release APKs as a build artifact (see `.github/workflows/build.yml`).

## Build
```
./gradlew :app:testDebugUnitTest   # tests: parser, protocol handling, history store, real socket loop vs fake server, UI logic
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease     # R8-shrunk, debug-signed
```
Requires JDK 17+ and the Android SDK (platform 35).
