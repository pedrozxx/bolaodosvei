---
name: bolao-design-system
description: Visual design system skill (OriginKit + Templens + Skiper UI) for Bolao dos Vei Jetpack Compose and SwiftUI interfaces.
---

# Bolão dos Véi — Obsidian Design System Skill

## Surface & Color Hierarchy
- **Canvas**: Pitch-black / matte obsidian (`#09090B`) on dark themes; crisp clean white (`#FAFAFA`) on royal light club themes.
- **Double-Nested Bento Cards**: Outer shell `RoundedCornerShape(22.dp)` with `1.dp` hairline border (`#222226`) containing an inset inner stage (`RoundedCornerShape(14.dp)`).
- **Club-Branded Primary CTAs & Selection**: primary pills (`Salvar`, `Enviar`) and selected states (day segment, league chip, dock pill) use the theme's `brandFill` with `onBrandFill` text. `brandFill` is the club accent when it stands out from the card (≥ 3:1, WCAG non-text contrast); otherwise it falls back to the achromatic pill (`#FFFFFF` / `#09090B` on dark, inverted on light). `onBrandFill` is pure black or white, whichever contrasts more (≥ 4.58:1 on any fill). Never put the club accent on time or status text: red clubs would read as "live".
- **Club Color Contract**: club accent used as text/icon goes through `brandText` (adjusted until ≥ 4.5:1 on card and surface). `ClubColorContractTest` enforces all three rules on the 68 club themes + default; iOS mirrors the math in `ClubContrast` (`ClubThemeBackdrop.swift`).
- **Club Band**: the club gradient + pattern live only behind the header/ticker (`ClubBand`, fading out by ~85% of its height), with the real club crest in the header. The rest of the canvas is the plain club gradient: no pattern, mascot or crest watermark behind scrolling content.
- **Semantic Telemetry Accents**: Emerald `#22C55E` (live/exact/positive), Gold `#F59E0B` (Coringa 2x / VIP), Live Red `#EF4444` (live match / locked), Cyan `#38BDF8` (Champions).

## Signature Components & 60fps Rules
- **Floating Pill Dock**: Centered translucent `CircleShape` dock floating `14.dp` above navigation insets; all scrollable screens MUST reserve `bottom = 104.dp`–`108.dp` padding.
- **Dynamic Island Live Ticker**: Compact `20.dp` rounded pill with monospace tabular clocks (`FontFamily.Monospace`); run infinite pulse animation **only** when `liveCount > 0`.
- **60/120fps Performance**: Always use `Modifier.drawWithCache` for `Canvas` backdrops/patterns, `ImageRequest.Builder().size(pxSize).crossfade(false)` for Coil thumbnails, and `contentType` on `LazyColumn` items.
- **Loading Overlay (`SplashIntroOverlay.kt`)**: Keep strictly pure black (`Color.Black`) with only the centered spinning soccer ball.
