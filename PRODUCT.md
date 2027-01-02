# Product

Android 10 and later (`minSdk 29`, `compileSdk 37`, `targetSdk 37`), written in Kotlin and Jetpack Compose. Per-app grayscale uses Android Modes and requires Android 15+. Package IDs live in [docs/building.md](docs/building.md).

## Three parts

| Part | Default | Choices | Limits and behavior |
| --- | --- | --- | --- |
| **Paper Home** | *Book* (ivory, Newsreader, left-aligned), plain favorites | *Bare* (DM Sans, centered by default); independent `Left` or `Center` alignment; Light, Dark or System; monochrome auto-icons; long-press to swap a favorite in place; next calendar event (all-day hidden, private as `Busy`); optional current weather (off by default, Open-Meteo by picked city or ~10 km rounded coarse location, Auto / °C / °F); customizable tap targets for clock, calendar and weather; All apps letter filter and accent-insensitive name or alias search | Runs strictly inside Paperquiet without external overlays |
| **Gentle Buzz** | 1 min, smart app rules | Off, 30 s, 1, 2, 5 or 10 min; `Soft` or `Clear` pulse; per-app `Buzz` / `Quiet` overrides; unified `Pause focus` (15 min / 1 hour, also from Quick Settings) | Buzzes in browsers, social feeds, short video, news and games. Silent on Home, Maps, Camera, banking, messengers, calls, audio recording and strict Do Not Disturb; resets after 2 min away. Runs inside Accessibility silently when enabled; without Accessibility, only apps opened from Home are recognized and any other app may buzz. |
| **Grayscale** *(Android 15+)* | All apps in `Color` | Per-app `Color`, `Always gray` or `On doom-scroll` (30 s default; 1, 2, 5 or 10 min); unified `Pause focus` (15 min / 1 hour); launcher-only `Pause before opening` (works on Android 10+ without Accessibility) | Uses Android Modes (keeps Always-On Display). `On doom-scroll` ignores horizontal swipes and short lists, holds 10 s, and restores color after ~25 s idle or on exit/lock |

## Boundaries

- **Excluded APIs:** `SYSTEM_ALERT_WINDOW`, `WRITE_SECURE_SETTINGS`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `PACKAGE_USAGE_STATS`, `POST_NOTIFICATIONS` and `RECEIVE_BOOT_COMPLETED`.
- **Excluded features:** App blockers, hard scroll lockouts, face-down locking, pickup counters, meditation timers, daily reflections and web readers.
- **Reachable and reversible:** Preview Paperquiet before setting default Home. Core calling, installers, permission dialogs and Android settings stay reachable and exempt from grayscale or pause rules. Every optional permission is explained first, and **Settings → Turn off focus and calendar** resets active rules (with confirmation; favorites and paper style stay).
- **Local-first:** No accounts, ads, analytics or screen capture. Preferences and calendar lookups stay on-device. Optional weather stays off until enabled. When turned on, the phone sends a city search or coordinates rounded to ~10 km (coarse location, only while Home is open) directly to Open-Meteo. Open-Meteo also sees the IP address and may keep logs for up to 90 days, with no Paperquiet server in between. Open-Meteo’s public API is non-commercial (move to a commercial plan or self-hosted proxy before any commercial tier).
- **Public previews:** Keep real calendars and personal app lists out of public previews, screenshots, docs, test reports and social media.

## References

[Olauncher](https://github.com/tanujnotes/Olauncher) · [Unlauncher](https://github.com/jkuester/unlauncher) · [KISS](https://github.com/Neamar/KISS) · [µLauncher](https://github.com/jrpie/launcher) · [Slate](https://github.com/braniik/slate) · [ThinkLauncher](https://github.com/MatiasDesuu/ThinkLauncher)
