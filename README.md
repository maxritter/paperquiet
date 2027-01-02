<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/mark-dark.svg">
  <img src="docs/img/mark-light.svg" alt="Paperquiet" width="68">
</picture>

<h1>Paperquiet<br><sub>The Android launcher for less scrolling</sub></h1>

**Paperquiet is an Android launcher that gives you a simpler Home screen, a short vibration in feeds, and optional grayscale for selected apps.**

<p>
  <a href="https://paperquiet.app/#install"><b>Google Play Beta</b></a> ·
  <a href="https://github.com/maxritter/paperquiet/releases"><b>GitHub Releases</b></a> ·
  <a href="https://paperquiet.app">paperquiet.app</a>
</p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/readme-hero-dark.webp">
  <img src="docs/img/readme-hero-light.webp" alt="Color feed with buzz arcs, the same feed in gray, and Paperquiet Book Home with weather and next meeting." width="840">
</picture>

<sub>Android 10+ (per-app grayscale: Android 15+) · GPL-3.0 · No account, ads or analytics</sub>

</div>

<table>
  <tr>
    <td width="33%" valign="top" align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/img/walkthrough-buzz-dark.webp">
        <img src="docs/img/walkthrough-buzz-light.webp" alt="Gentle Buzz settings showing the 1-minute interval and Soft and Clear waveforms." width="260">
      </picture>
      <p><b>Gentle Buzz</b><br>A short vibration every minute in feeds. Choose the interval and strength.</p>
    </td>
    <td width="33%" valign="top" align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/img/walkthrough-grayscale-dark.webp">
        <img src="docs/img/walkthrough-grayscale-light.webp" alt="Grayscale settings with a 30-second scrolling delay and all apps still in color." width="260">
      </picture>
      <p><b>Grayscale</b><br>Turn selected apps gray on open or after 30 seconds of scrolling (Android 15+).</p>
    </td>
    <td width="33%" valign="top" align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/img/walkthrough-home-dark.webp">
        <img src="docs/img/walkthrough-home-light.webp" alt="Paperquiet Book Home with weather, next meeting and favorites." width="260">
      </picture>
      <p><b>Paper Home</b><br>Your favorites, weather and next event in Book or Bare.</p>
    </td>
  </tr>
</table>

**Privacy.** Your settings and calendar stay on your phone. Weather is optional and uses Open-Meteo.

<details>
<summary><b>Permissions and weather</b></summary>

| Access | What it enables |
| --- | --- |
| **Accessibility** | App detection and vertical scrolling for Gentle Buzz and grayscale. Screen text stays unread. |
| **Android Modes** *(Android 15+)* | Per-app grayscale using Android’s built-in Modes without overlays. |
| **Calendar** | Shows your next event on Home without storing it. |
| **Approximate location** | Weather for your current area, rounded to about 10 km, foreground only. |

Weather is off by default. City search goes to `geocoding-api.open-meteo.com`, and forecasts send rounded coordinates (~10 km) to `api.open-meteo.com`. Open-Meteo also sees your IP address and may retain request logs for up to 90 days. There is no account and no Paperquiet server in between.

</details>

<details>
<summary><b>How focus controls work</b></summary>

- In **Settings**, pause Gentle Buzz, grayscale and opening prompts together for **15 minutes** or **1 hour**.
- The **Quick Settings** tile pauses them for 15 minutes. Tap it again to resume.
- Pick which apps open when you tap the clock, date or weather under **Settings → Shortcuts**.
- Before uninstalling, open **Settings → Turn off focus and calendar** (and turn off Weather separately if enabled). Switch launchers anytime in Android **Settings → Default apps → Home app**.

</details>

## Build from source

Requires **Java 21**, **Android SDK Platform 37.1**, and **Build Tools 37.0.0**. See the [build guide](docs/building.md) for variants and signing.

```bash
git clone https://github.com/maxritter/paperquiet.git
cd paperquiet
./gradlew :app:assemblePersonal
```

---

<div align="center">

[Product](PRODUCT.md) · [Design](DESIGN.md) · [Building](docs/building.md) · [Releases](docs/release.md) · [Contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md) · [Security](SECURITY.md)

Open source under [GNU GPL v3.0](LICENSE) · Made by [Max Ritter](https://maxritter.net)

</div>
