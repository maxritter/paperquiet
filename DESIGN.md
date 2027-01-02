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

## Paper styles (Android)

| Style | Typeface | Light sheet / ink | Dark sheet / ink | Default alignment | Ornament |
| --- | --- | --- | --- | --- | --- |
| ***Book*** | Newsreader | `#f7f3e9` / `#2a261f` | `#1a1713` / `#f2eee4` | Left (`Left` / `Center`) | `Horizon` line drawing (left-aligned) |
| ***Bare*** | DM Sans | `#ffffff` / `#10100f` | `#10100f` / `#ffffff` | Centered (`Left` / `Center`) | None |

In dark mode, *Book* shifts to lantern-lit cedar with a subtle upper-left terracotta wash (`#b45c35`) over procedural paper grain strictly inside `Paper(...)`. Monochrome auto-icons are optional on left-aligned Home and in All apps.

## Website tokens

| Surface | Light | Dark |
| --- | --- | --- |
| Website paper | `#fbf4e7` | `#1a1713` |
| Raised sheet | `#fffcf5` | `#241f19` |
| Primary ink | `#2a261f` | `#f2eee4` |
| Secondary ink | `#5c5448` | `#cec5b4` |
| Hairline | `#cfc5b3` | `#3c3329` |
| Illustration accent | `#b45c35` | `#e08b64` |
| Link accent | `#9a4526` | `#e89a6e` |

## Illustrations and icons

- **Geometry:** `24 × 24` viewBox, `1.5px` strokes, round caps and joins (`vector-effect: non-scaling-stroke`).
- **Sizes:** `16px` inline facts, `26px` mobile panel illustrations, `36px` desktop panel illustrations.
- **Color:** Terracotta for explanatory illustrations, ink for navigation and controls. No decorative icon boxes or gradients behind icons.
- **Role:** Screenshots show interactions, icons mark categories, captions carry only the missing fact.

## Screen layout

```text
Home
├── Folio row          date (→ calendar) · weather (→ weather app/settings)
├── Clock              tabular numerals (→ clock/alarms) + Horizon on Book
├── Next event         optional calendar line
├── Favorites          plain text list (long-press to swap or configure)
└── Bottom bar         All apps · Settings
```

```text
Settings
├── Setup reminder     shown when needed
├── Pause focus        15 min / 1 hour (when focus rules are active)
├── Home               Favorites · Appearance · Next calendar event · Weather · Shortcuts · Hidden apps
├── Focus              Gentle Buzz · Grayscale
├── Setup              optional permissions and launcher check
└── Turn off focus and calendar
```

## Responsive and accessibility

- Keep at least `48 dp` touch targets (`56 dp` for primary rows) with safe-drawing and IME insets.
- Large font scales stack rows across screen-specific thresholds (`1.25–1.5`).
- Home switches to wide layout in landscape, above `560 dp` width, or when height `< 465 dp` and width `> 420 dp` (wide Home caps at `1000 dp`; other pages cap at `540 dp`).
- Explain every optional permission in plain words before opening Android settings.

## Repository visuals

README visuals in `docs/img/` provide matching light and dark studio prints using real emulator captures with consistent clocks. Public preview rules live in [PRODUCT.md](PRODUCT.md).
