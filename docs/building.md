# Building Paperquiet from source

## Prerequisites

- **Java 21** (Temurin or OpenJDK 21)
- **Android SDK:** `platforms;android-37.1`, `build-tools;37.0.0`, `platform-tools` (`adb`)
- `ANDROID_HOME` set, with `$ANDROID_HOME/platform-tools` and `$ANDROID_HOME/build-tools/37.0.0` on `PATH`

## Build variants

| Variant | Application ID | Notes | Task |
| --- | --- | --- | --- |
| `personal` | `net.maxritter.paperquiet` | Minified local APK signed with your debug key, no billing | `./gradlew :app:assemblePersonal` |
| `website` | `net.maxritter.paperquiet.direct` | Minified unsigned FOSS APK for GitHub Releases | `./gradlew :app:assembleWebsite` |
| `play` | `net.maxritter.paperquiet.direct` | Google Play AAB (`-PclosedBeta=true` builds closed beta without Play Billing) | `./gradlew -PclosedBeta=true :app:bundlePlay` |
| `sandbox` | `net.maxritter.paperquiet.sandbox` | Debug build for isolated payment testing | `./gradlew :app:assembleSandbox` |

## Build and install locally

```bash
git clone https://github.com/maxritter/paperquiet.git
cd paperquiet

# Build and install the personal APK on one connected device (list serials with: adb devices)
scripts/pixel.sh <SERIAL> install
```

## Sign an unsigned FOSS release APK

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

## Verification

Run debug unit tests and lint for `debug`, `personal`, `website` and `play`:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintPersonal :app:lintWebsite :app:lintPlay
```

To verify Gentle Buzz timing on the `personal` build, set a 30-second or 1-minute interval with `Clear` strength. Keep a buzz-eligible app such as Chrome open on an Android 10–17 device or emulator:

```bash
python3 scripts/check-usage-reminder.py <SERIAL> --minutes 1 --strength Clear
```
