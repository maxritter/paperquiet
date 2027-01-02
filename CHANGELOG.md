# Changelog

FOSS APKs are published on [GitHub Releases](https://github.com/maxritter/paperquiet/releases).

## 0.7.2 – 2027-01-02

### Added
- Support for **Android 10 and later** (`minSdk = 29`). Paper Home, Gentle Buzz, Pause before opening, Weather, Calendar, Shortcuts, and in-app language switching run across Android 10–17; per-app grayscale via Android Modes stays clearly marked as Android 15+.
- **30-second** option for **Gentle Buzz** (`Off`, `30s`, `1m`, `2m`, `5m`, `10m`) and **Grayscale** (`30s`, `1m`, `2m`, `5m`, `10m`). Scroll grayscale now defaults to `30s`.
- Unified **Pause focus** card at the top of Settings (`15 min` / `1 hour`, synced with the Quick Settings tile) that pauses Gentle Buzz, Grayscale, and Pause before opening together.

### Changed
- Streamlined Settings and onboarding hierarchy, labels, and copy across English and German, with consistent icons on every row and a single scrollable list in Grayscale.
- Gentle Buzz now runs directly inside Paperquiet's Accessibility service when enabled, removing background foreground-service noise.

### Removed
- `POST_NOTIFICATIONS` and `RECEIVE_BOOT_COMPLETED` permissions from the manifest and setup flow.

## 0.7.1 – 2027-01-01

### Added
- Configurable **Turn gray after scrolling** delay (**Settings → App grayscale**) with `1`, `2` (default), `5`, or `10` minute options so grayscale does not trigger after a brief scroll.

### Fixed
- Reliable color recovery 25 seconds after scrolling stops by unifying Accessibility scroll timestamps on `SystemClock.uptimeMillis()` and ignoring synthetic background scroll pulses on apps with explicit scroll deltas.

## 0.7.0 – 2027-01-01

### Added
- Customizable **Home shortcuts** (**Settings → Home shortcuts**) to choose which app opens when tapping the clock, date, or weather on Home.
- Smart per-app Gentle Buzz defaults (1-minute default) for browsers, feeds, short video, news and games. Stays quiet on Home, utilities, calls and strict Do Not Disturb, with per-app overrides.
- Independent `Left` and `Center` Home alignment for both *Book* and *Bare*, live miniature Home preview in Appearance and onboarding, and long-press replacement of Home favorites in place.
- Letter filtering on the All apps alphabet rail, dedicated Favorites picker with search and monochrome icons, and unified per-app controls.
- Per-app doom-scroll grayscale using Android Modes (no screen overlays), restoring color after about 25 seconds idle or when leaving the app.
- Launcher-only **Pause before opening** per app without Accessibility access.

### Changed
- Rebuilt optional Home **Weather** on the folio line beside the date, powered by Open-Meteo (off by default). Pick a city or use approximate location rounded to about 10 km, choose Auto / °C / °F units, and refresh hourly with a 3-hour stale window.
- Open-sourced the Android application under GNU GPL v3.0.

### Removed
- Screen overlays, `WRITE_SECURE_SETTINGS`, usage-stats access (`PACKAGE_USAGE_STATS`), 60-second scroll lockouts, cross-app launch interception and face-down locking.
- Reader, Meditation, daily reflections, pickup counters, notification listeners and unused themes.

## 0.6.4 – 2026-12-14

- Shipped the Google Play closed beta and direct APK channels without Play Billing.
- Hid all-day calendar entries on Home by default, with an opt-in toggle in calendar settings.

## 0.6.1 – 2026-12-13

- First public release for Android 15 and later with English and German support.
