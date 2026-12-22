# Design System Master — Quiz Arena (UI/UX Pro Max)

> Generated & curated via `ui-ux-pro-max` skill (Minimalism & Swiss Style · Variance 3/10 · Motion 4/10 · Density 6/10) for Android Native Material 3.

## 1. Visual Direction (Anti-AI-Slop Principles)
- **Style:** Warm Swiss Editorial Minimalism (Craft / Linear / Notion Mobile aesthetic).
- **Zero Emoji Structural Icons:** Never use emojis (`✨ 🔥 ⚙️ 🔒 📄 ⚔️ 🌙`) for navigation, section headings, buttons, badges, or controls. Use a single unified 24dp rounded-stroke (1.8dp) Vector Icon library. Emojis are reserved exclusively for user-chosen Animal Avatars (`AvatarHelper`).
- **Tactile Surface Hierarchy:** Warm stone paper canvas (`#F7F6F2` Light / `#111113` Dark) with crisp elevated cards (`#FFFFFF` Light / `#1A1A1E` Dark) framed by delicate 1dp warm hairline strokes (`#E6E4DE` / `#2A2A31`). No invisible borderless gray blobs and no clashing heavy black bricks.
- **Typography:** Global `Plus Jakarta Sans` (Regular 400, Medium 500, SemiBold 600, Bold 700) bundled offline in `res/font/`, providing crisp geometric legibility and native Vietnamese diacritics.

## 2. Color Tokens (WCAG AA >= 4.5:1 verified)

| Token | Light Mode | Dark Mode | Role |
|---|---|---|---|
| `canvas_bg` | `#F7F6F2` | `#111113` | Warm stone paper / Deep warm obsidian background |
| `surface_sheet` / `surface_card_soft` | `#FFFFFF` | `#1A1A1E` | Elevated primary cards & sheets |
| `surface_card_stroke` | `#E6E4DE` | `#2A2A31` | Subtle 1dp card borders |
| `surface_input_soft` | `#EFECE6` | `#24242A` | Recessed inputs, subtle pills & inner chips |
| `brand_coral` | `#E54826` | `#F05A3A` | Primary brand terracotta-vermilion CTA & active accents |
| `brand_coral_soft` | `#FCEEE9` | `#2E1B17` | Soft tinted semantic container |
| `cta_jet_bg` / `dock_bg` | `#18181B` | `#202026` | Refined Zinc-900 obsidian primary dark surfaces |
| `ink_primary` | `#18181B` | `#F4F4F5` | Primary ink (>15:1 contrast) |
| `ink_secondary` | `#52525B` | `#A1A1AA` | Secondary body ink (>=7.0:1 contrast) |
| `ink_muted` | `#6E6E77` | `#8E8E98` | Metadata & captions (>=4.6:1 contrast) |

## 3. Component & Layout Rules
- **Spacing Rhythm:** 4dp / 8dp grid (`16dp` horizontal gutters, `12dp` card gaps, `14–16dp` internal card padding).
- **Touch Targets:** Minimum `40–48dp` interactive controls with clear ripple feedback (`selectableItemBackground` / `MaterialButton`).
- **Editorial Quiz Cards (`item_quiz_set`):** Left-aligned editorial hierarchy (semantic tinted squircle vector badge + subtle difficulty pill on top row -> crisp 2-line title -> author -> hairline divider -> question/time metadata + subtle action button).
- **Category Filter Bar (`CurvedArcCategoryBar`):** Clean horizontal pill filter rail — monochrome neutral inactive pills (`#FFFFFF` + `1dp` warm border) transitioning to Obsidian (`#18181B`) active pill with crisp white ink, eliminating gimmicky rainbow circles.

## 4. Five Curated Interactive Themes (`QuizThemeCatalog` + `ThemeAtmosphereView`)
All 4 atmospheric themes follow the UI/UX Pro Max **Glassmorphism** checklist (deep multi-stop backdrop gradient + gentle ambient particles respecting Reduced Motion + high-opacity tinted glass surfaces with `1dp` specular borders + >= 7:1 text contrast):

| Theme ID | Tên hiển thị | Palette / Backdrop | Ambient Canvas Effect |
|---|---|---|---|
| `default` | Mặc định | Warm Stone `#F7F6F2` / Obsidian `#111113`, Coral `#E54826` | Clean static editorial canvas |
| `christmas` | Tuyết Giáng Sinh | Alpine Winter `#0E1F30` → `#214A63`, Berry `#E11D48` / Pine `#34D399` | Layered gently falling snowflakes |
| `ocean` | Biển Sâu | Abyssal Aqua `#041422` → `#0E4A6E`, Bioluminescent Cyan `#22D3EE` | Rising translucent bubbles & underwater caustic beams |
| `forest` | Rừng Xanh | Misty Canopy `#091D15` → `#1B4B35`, Emerald `#34D399` / Firefly Gold `#FBBF24` | Soft pulsing drifting golden fireflies |
| `space` | Không Gian | Deep Nebula `#070614` → `#1E154A`, Starlight Violet `#A78BFA` / Nova `#38BDF8` | Twinkling multi-depth starfield & periodic shooting star |
