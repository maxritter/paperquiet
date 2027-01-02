# Product

Android 10 and later (`minSdk 29`, `compileSdk 37`, `targetSdk 37`), written in Kotlin and Jetpack Compose. Per-app grayscale uses Android Modes and requires Android 15+. Package IDs live in [docs/building.md](docs/building.md).

## Defaults

| Feature | Default | Available on |
| --- | --- | --- |
| **Paper Home** | *Book*, left-aligned, system theme | Android 10+ |
| **Gentle Buzz** | Every minute in eligible apps | Android 10+ |
| **Grayscale** | All apps in color | Android 15+ |
| **Scrolling delay** | 30 seconds when enabled | Android 15+ |
| **Pause before opening** | Off | Android 10+ |
| **Weather** | Off | Android 10+ |

## Home

- **Styles:** *Book* (ivory, Newsreader, left-aligned) or *Bare* (DM Sans, centered by default). Both support `Left` / `Center` alignment and Light / Dark / System themes.
- **Favorites:** Plain text list with optional monochrome auto-icons on left-aligned Home and All apps. Long-press to swap a favorite in place or open app options.
- **Calendar & weather:** Next calendar event on Home (all-day hidden by default, private events shown as `Busy`). Optional Open-Meteo weather by picked city or ~10 km rounded coarse location (`Auto` / `°C` / `°F`).
- **Navigation:** Customizable tap shortcuts for clock, date and weather. All apps alphabet rail and accent-insensitive name or alias search.

## Gentle Buzz

- **Intervals & feel:** `Off`, `30s`, `1`, `2`, `5` or `10 min`; `Soft` or `Clear` vibration; per-app `Buzz` / `Quiet` overrides.
- **Smart defaults:** Buzzes in browsers, social feeds, short video, news and games. Silent on Home, Maps, Camera, banking, messengers, calls, audio recording and strict Do Not Disturb. Resets after 2 minutes away.
- **Runtime:** Runs silently inside Accessibility when enabled. Without Accessibility, only apps opened from Home are recognized; switching via notifications or Recents may still buzz (and Android 10–12 shows a minimized foreground-service entry).

## Grayscale (Android 15+)

- **Per-app modes:** `Color`, `Always gray`, or `On doom-scroll` (`30s`, `1`, `2`, `5` or `10 min`).
- **Engine:** Uses Android Modes (`AutomaticZenRule` + `ZenDeviceEffects`) with no overlays, keeping Always-On Display active.
- **Doom-scroll detection:** Ignores horizontal swipes and short lists, holds for 10 seconds once active, and restores color after ~25 seconds idle or on app exit/lock.
- **Migration note:** Upgrading from `0.7.1` preserves explicit `1`, `5` or `10 min` choices in `PaperPrefs.kt` and adopts the new `30s` default for the prior 2-minute default.

## Focus controls

- **Pause before opening:** Launcher-only prompt per app (works on Android 10+ without Accessibility).
- **Shared pause:** `Pause focus` at the top of Settings pauses Gentle Buzz, Grayscale and opening prompts together for `15 min` or `1 hour`. The Quick Settings tile pauses for `15 min` (tap again to resume).
- **Reset:** **Settings → Turn off focus and calendar** resets active focus rules and calendar visibility with confirmation while keeping favorites and paper style.

## Privacy and boundaries

- **Excluded APIs:** `SYSTEM_ALERT_WINDOW`, `WRITE_SECURE_SETTINGS`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `PACKAGE_USAGE_STATS`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`.
- **Excluded features:** App blockers, hard scroll lockouts, face-down locking, pickup counters, meditation timers, daily reflections and web readers.
- **Reachable and reversible:** Preview Paperquiet before setting default Home. Calling, installers, permission dialogs and Android settings stay exempt from grayscale and pause rules.
- **Local-first:** No accounts, ads, analytics or screen capture. Optional weather sends a city search or ~10 km rounded coordinates (only while Home is open) to Open-Meteo. Open-Meteo sees the IP address and may keep logs for up to 90 days; its public API is non-commercial.
- **Public previews:** Keep real calendars and personal app lists out of public previews, screenshots, docs, test reports and social media.

## References

[Olauncher](https://github.com/tanujnotes/Olauncher) · [Unlauncher](https://github.com/jkuester/unlauncher) · [KISS](https://github.com/Neamar/KISS) · [µLauncher](https://github.com/jrpie/launcher) · [Slate](https://github.com/braniik/slate) · [ThinkLauncher](https://github.com/MatiasDesuu/ThinkLauncher)
