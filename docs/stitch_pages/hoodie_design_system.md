---
name: "Hoodie — Design System"
description: "Calm, clean, practical Material 3 light-mode design system for Hoodie, a Turkish neighborhood and city guide app."
---

## Overview

Hoodie is a calm, clean, and practical native Android (Material 3, 360x800dp portrait, light mode) city guide where people discover nearby places on a map, add new places, write reviews, and save favorites. The visual craft relies on generous whitespace, clear typographic hierarchy, and authentic photography rather than decorative chrome.

- **Aesthetic:** Minimalist, utilitarian Material 3 in light mode.
- **No decorative effects:** No gradients, no glassmorphism (`backdrop-blur`), no glow, no decorative illustrations, and no emoji.
- **Containment:** Separate list items with spacing or thin `1px` dividers (`#E1E6E4`), never wrapping every item in a bordered or shadowed card.

## Colors

The palette is anchored by crisp white primary surfaces, muted sage-tinted secondary surfaces, deep charcoal ink, and a single forest-green accent (`#2E6B5E`) for primary actions, selected states, and map pins. Amber (`#B8860B`) is reserved strictly for rating stars.

- **Primary (`#2E6B5E`):** Primary filled buttons, active chips, selected map pins, and brand mark.
- **Surface (`#FFFFFF`):** Main screen background and bottom sheets.
- **Surface Secondary (`#F4F6F5`):** Input fields, unselected chips, and no-photo placeholders.
- **On Surface (`#1B1F1E`):** Primary headings, body text, and icons.
- **On Surface Secondary (`#66706D`):** Supporting metadata, subtitles, timestamps, and hints.
- **Outline / Divider (`#E1E6E4`):** Hairline `1px` dividers and outlined button strokes.
- **Star Amber (`#B8860B`):** Rating stars only.

```yaml
colors:
  primary: "#2E6B5E"
  on-primary: "#FFFFFF"
  primary-container: "#E6F0ED"
  on-primary-container: "#1B1F1E"
  surface: "#FFFFFF"
  on-surface: "#1B1F1E"
  surface-secondary: "#F4F6F5"
  on-surface-secondary: "#66706D"
  outline: "#E1E6E4"
  divider: "#E1E6E4"
  star-amber: "#B8860B"
  user-location: "#1A73E8"
  error: "#BA1A1A"
  on-error: "#FFFFFF"
  dark-primary: "#8FD3C1"
  dark-on-primary: "#121615"
  dark-primary-container: "#233631"
  dark-on-primary-container: "#E8ECEA"
  dark-surface: "#121615"
  dark-on-surface: "#E8ECEA"
  dark-surface-secondary: "#1C2220"
  dark-on-surface-secondary: "#9BA5A2"
  dark-outline: "#2B3330"
  dark-divider: "#2B3330"
```

## Typography

**Figtree** is used across every role for clean geometric legibility on mobile screens. Numbers (ratings, distances, review counts) use `tabular-nums`.

```yaml
typography:
  screen-title:
    fontFamily: "Figtree"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 32px
    letterSpacing: -0.25px
  section-title:
    fontFamily: "Figtree"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Figtree"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-lg-medium:
    fontFamily: "Figtree"
    fontSize: 16px
    fontWeight: 500
    lineHeight: 24px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Figtree"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  body-md:
    fontFamily: "Figtree"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Figtree"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.1px
```

## Layout & Spacing

Designed for a `360x800dp` portrait Android viewport on a strict `8dp` (`8px`) spacing grid with `16dp` (`16px`) horizontal side margins. All interactive controls maintain a minimum `48dp` (`48px`) touch target height/width.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  xl: 32px
  2xl: 48px
```

## Elevation & Depth

Surfaces are flat by default, relying on background contrast (`#FFFFFF` vs `#F4F6F5`) and `1px` `#E1E6E4` dividers to organize hierarchy. Soft elevation shadows (`0 2px 8px rgba(27, 31, 30, 0.12)`) are used **only** on controls floating over the full-screen map (floating pill button, icon buttons, FAB, and the compact place preview sheet).

## Shapes

Consistent `12dp` (`12px`) corner radius on primary buttons, text fields, photo thumbnails, and bottom sheet top corners. Full pill (`9999px`) is reserved for floating map pill controls, circular icon buttons, and single-select filter/category chips.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  full: 9999px
```

## Motion & Micro-interaction

Transitions are crisp and understated, honoring `prefers-reduced-motion`. Only `transform`, `opacity`, and color properties animate.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

- **Language:** All UI copy is in Turkish, concise, and practical.
- **Hierarchy:** One primary filled button per screen for the main action; secondary actions use outlined or text buttons.
- **Restraint:** No unrequested features (no profile, social feed, onboarding, promotions, pricing, or opening hours).
- **Formatting:** Turkish decimal comma for ratings (`4,6`), metric distances (`350 m`), and Turkish dates (`14 Mayıs 2025`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **List** → `@components/list.html` — `list-single`, `list-two-line`, `list-leading-icon`, `list-trailing-action`, `list-interactive`, `list-interactive-2`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
