# טיימר קולי (Voice Timer)

A Hebrew voice timer for Android. Tap the mic and say "טיימר ל-40 דקות", "טיימר לעשר דקות",
"טיימר לשעה וחצי"… The timer rings on the alarm stream, even with the screen locked, until you press **עצור**.

## Install on the phone
1. Open **Releases** on this repo (on the phone) and tap `voice-timer.apk`.
2. Allow installing from this source when Android asks, then **Install**.
3. Open the app and allow: microphone, notifications.
4. Samsung: Settings → Apps → טיימר קולי → Battery → **Unrestricted**.

## Updates
Every push to `main` builds a new APK and publishes it as a Release (`.github/workflows/build.yml`).
The app checks the latest Release each time it opens and installs it. The first update asks you to
allow "Install unknown apps" for this app and to confirm once; after that it updates by itself.
It never updates while a timer is running or ringing.

## Commands
- `טיימר ל<זמן>`: numbers in digits or words, דקה / דקות / שעה / שעתיים / שניות, חצי / רבע / וחצי / ורבע.
- `בטל טיימר`: cancels the running timer.
A new timer replaces the current one.

## Signing key
`keystore/voice-timer.jks` is the fixed signing key, kept in the repo so every build can update the
installed app. Updates only come from this repo's Releases, so keep push access to the repo private.
