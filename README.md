<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/mark-dark.svg">
  <img src="docs/img/mark-light.svg" alt="Paperquiet" width="68">
</picture>

<h1>Paperquiet<br><sub>The Android launcher for less scrolling</sub></h1>

**A plain Home screen, a short buzz every minute in feeds, and optional grayscale — without locking you out.**

<p>
  <a href="https://paperquiet.app/#install"><b>Google Play Beta</b></a> ·
  <a href="https://github.com/maxritter/paperquiet/releases"><b>GitHub Releases</b></a> ·
  <a href="https://paperquiet.app">paperquiet.app</a>
</p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/readme-hero-dark.webp">
  <img src="docs/img/readme-hero-light.webp" alt="Color feed with buzz arcs, the same feed in gray, and Paperquiet Book Home with weather and next meeting." width="840">
</picture>

<sub>Android 15+ · GPL-3.0 · No account, ads or analytics</sub>

</div>

<table>
  <tr>
    <td width="33%" valign="top" align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/img/walkthrough-buzz-dark.webp">
        <img src="docs/img/walkthrough-buzz-light.webp" alt="Gentle Buzz settings showing the 1-minute interval and Soft and Clear waveforms." width="260">
      </picture>
      <p><b>Gentle Buzz</b><br>A short pulse in feeds and games. Quiet in maps, camera and calls.</p>
    </td>
    <td width="33%" valign="top" align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/img/walkthrough-grayscale-dark.webp">
        <img src="docs/img/walkthrough-grayscale-light.webp" alt="App grayscale settings with Chrome set to On doom-scroll." width="260">
      </picture>
      <p><b>App grayscale</b><br>Turn chosen feeds gray as you scroll using Android Modes.</p>
    </td>
    <td width="33%" valign="top" align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/img/walkthrough-home-dark.webp">
        <img src="docs/img/walkthrough-home-light.webp" alt="Paperquiet Book Home with weather, next meeting and favorites." width="260">
      </picture>
      <p><b>Paper Home</b><br>Weather, next meeting and your favorites. Book or Bare, light or dark.</p>
    </td>
  </tr>
</table>

**Calm without lockouts.** Paperquiet never blocks apps or reads your screen. Pick which apps open when you tap the clock, date or weather, or pause grayscale for 15 minutes from Quick Settings.

**Private by default.** Settings and calendar stay on your phone. Optional weather is off until you turn it on.

## Build from source

Requires Java 21 and Android SDK 37.0. See the [build guide](docs/building.md) for variants and signing.

```bash
git clone https://github.com/maxritter/paperquiet.git
cd paperquiet
./gradlew :app:assemblePersonal
```

<details>
<summary><b>Permissions, privacy and technical details</b></summary>

- **No overlays, no ADB, no usage stats.** Paperquiet does not declare `SYSTEM_ALERT_WINDOW`, `WRITE_SECURE_SETTINGS` or `PACKAGE_USAGE_STATS`. Per-app grayscale uses Android Modes (`AutomaticZenRule` with `ZenDeviceEffects`), keeping Always-On Display active.
- **Scoped Accessibility.** Optional; observes foreground app switches and vertical scrolling only. Window content and text are never read.
- **Optional weather.** Off by default. City search goes to `geocoding-api.open-meteo.com`, and forecasts send the chosen city's or your area's coordinates (~10 km rounded, read only while Paperquiet is open) straight to `api.open-meteo.com`. Open-Meteo also sees your IP address and may retain request logs for up to 90 days. No account and no Paperquiet server in between.

| Permission | Used for |
| --- | --- |
| **Android Modes** | Per-app grayscale without PC, ADB or overlays. |
| **Accessibility** | App switches for grayscale and Gentle Buzz, plus vertical scrolling for doom-scroll grayscale. |
| **Notifications** | Ongoing Gentle Buzz `Pause 1 hour` and `Turn off` controls. |
| **Calendar** | Reads your next visible event on Home without storing it. |
| **Approximate location** | Optional for Weather (*Use current area*, rounded to ~10 km, foreground only). |

Before uninstalling, open **Settings → Turn off all controls** (and turn off Weather separately under **Settings → Weather** if enabled). Switch launchers anytime in Android **Settings → Default apps → Home app**.

</details>

---

<div align="center">

[Product](PRODUCT.md) · [Design](DESIGN.md) · [Building](docs/building.md) · [Releases](docs/release.md) · [Contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md) · [Security](SECURITY.md)

Open source under [GNU GPL v3.0](LICENSE) · Made by [Max Ritter](https://maxritter.net)

</div>
