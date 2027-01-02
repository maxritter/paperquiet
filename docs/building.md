# Building Paperquiet from source

## Prerequisites

- **Java 21** (Temurin or OpenJDK 21)
- **Android SDK:** `platforms;android-37.1`, `build-tools;37.0.0`, `platform-tools` (`adb`)
- `ANDROID_HOME` set, with `$ANDROID_HOME/platform-tools` and `$ANDROID_HOME/build-tools/37.0.0` on `PATH`

## Build and install locally

```bash
git clone https://github.com/maxritter/paperquiet.git
cd paperquiet
./gradlew :app:assemblePersonal
```

Output:

```text
app/build/outputs/apk/personal/app-personal.apk
```

Install on a connected device (list serials with `adb devices`):

```bash
scripts/pixel.sh <SERIAL> install
```

## Build variants

Website and Play share `net.maxritter.paperquiet.direct`. Personal and sandbox stay separate installations.

| Goal | Variant | Application ID | Artifact | Signing | Task |
| --- | --- | --- | --- | --- | --- |
| Run locally | `personal` | `net.maxritter.paperquiet` | APK | Debug key | `./gradlew :app:assemblePersonal` |
| Public FOSS APK | `website` | `net.maxritter.paperquiet.direct` | APK | Unsigned | `./gradlew :app:assembleWebsite` |
| Play closed beta | `play` (`-PclosedBeta=true`) | `net.maxritter.paperquiet.direct` | AAB | Play upload key | `./gradlew -PclosedBeta=true :app:bundlePlay` |
| Payment tests | `sandbox` | `net.maxritter.paperquiet.sandbox` | APK | Debug key | `./gradlew :app:assembleSandbox` |

## Verification

Run unit tests and lint across `debug`, `personal`, `website` and `play`:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintPersonal :app:lintWebsite :app:lintPlay
```

To verify Gentle Buzz timing on the `personal` build, set Gentle Buzz to **1 minute** and **Clear**. Open Chrome, keep the phone unlocked and run the check. It waits for two completed vibrations and verifies the interval:

```bash
python3 scripts/check-usage-reminder.py <SERIAL> --minutes 1 --strength Clear
```

## Maintainer: sign a FOSS release APK

```bash
./gradlew :app:assembleWebsite

"$ANDROID_HOME/build-tools/37.0.0/apksigner" sign \
  --ks /path/to/your-keystore.p12 \
  --ks-key-alias paperquiet \
  --v4-signing-enabled false \
  --out Paperquiet.apk \
  app/build/outputs/apk/website/app-website-unsigned.apk

"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify Paperquiet.apk
```
