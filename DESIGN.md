---
name: "Paperquiet"
description: "Minimalist Android launcher with Book and Bare paper styles."
colors:
  book-sheet: "#f7f3e9"
  book-ink: "#2a261f"
  bare-sheet: "#ffffff"
  bare-ink: "#10100f"
  icon-bg: "#f8f3e6"
  mark-sun: "#b45c35"
  mark-hills: "#24251d"
typography:
  book:
    fontFamily: "Newsreader, serif"
  bare:
    fontFamily: "DM Sans, sans-serif"
---

# Design System: Paperquiet

Paperquiet treats Home like a printed page: generous margins, tabular numerals, thin hairlines and high-contrast ink on paper stock.

## Paper styles

| Style | Typeface | Default alignment | Ornament | Auto-icons |
| --- | --- | --- | --- | --- |
| ***Book*** | Newsreader serif | Left (`Left` / `Center` toggle) | `Horizon` sun/moon line drawing (left-aligned) | Optional on left-aligned Home and in All apps |
| ***Bare*** | DM Sans | Centered (`Left` / `Center` toggle) | None | Optional on left-aligned Home and in All apps |

Sheet and ink tokens live in the front matter above; *Bare* inverts cleanly in Dark mode, while *Book* shifts to lantern-lit dark cedar (`#1a1713` sheet, `#f2eee4` ink) with an almost-imperceptible upper-left sunlit wash (`#b45c35`) over subtle procedural grain strictly inside Paperquiet’s Compose `Paper(...)` container.

## Screen layout

- **Home zones:** Running head with a newspaper folio line (date left → calendar, optional ink-only weather right → weather app or settings on left-aligned Home; `Date · icon temp` on centered Home; drops condition first then shortens date in tight space; same folio row under the rule on wide Home), clock → alarms/clock app, `Horizon` on left-aligned *Book*, and an optional next-event line. Below sit the Favorites list (long-press to replace or open options) and bottom bar (`All apps`, `Settings`).
- **Settings groups:** **Home** (Favorites, Appearance, Next calendar event, Weather, Home shortcuts, Hidden apps), **Focus** (Gentle Buzz, App grayscale), **Setup**, and **Turn off all controls** (with confirmation).

## Responsive and accessibility

- Maintain at least `48 dp` touch targets (`56 dp` for primary rows) with safe-drawing and IME insets.
- Large font scales switch rows to stacked layouts across screen-specific thresholds (`1.25–1.5`).
- Home switches to its wide layout in landscape, above `560 dp` width, or when height is below `465 dp` and width exceeds `420 dp`. Landscape Home expands to `1000 dp`; other pages stay capped at `540 dp`.
- Explain every optional permission in plain words before opening Android settings.

## Repository visuals

Repository README visuals in `docs/img/` provide matching light and dark studio prints using real emulator captures with consistent clocks. Public preview rules live in [PRODUCT.md](PRODUCT.md).
