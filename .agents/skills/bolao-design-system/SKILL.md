---
name: bolao-design-system
description: Visual design system skill (OriginKit + Templens + Skiper UI) for Bolao dos Vei Jetpack Compose and SwiftUI interfaces.
---

# Bolão dos Véi — Obsidian Design System Skill

## Surface & Color Hierarchy
- **Canvas**: Pitch-black / matte obsidian (`#09090B`) on dark themes; crisp clean white (`#FAFAFA`) on royal light club themes.
- **Double-Nested Bento Cards**: Outer shell `RoundedCornerShape(22.dp)` with `1.dp` hairline border (`#222226`) containing an inset inner stage (`RoundedCornerShape(14.dp)`).
- **High-Contrast Achromatic Primary CTAs**: Pure `#FFFFFF` pill (`CircleShape`) with `#09090B` foreground on dark themes; inverted `#09090B` pill with `#FFFFFF` foreground on light themes.
- **Semantic Telemetry Accents**: Emerald `#22C55E` (live/exact/positive), Gold `#F59E0B` (Coringa 2x / VIP), Live Red `#EF4444` (live match / locked), Cyan `#38BDF8` (Champions).

## Signature Components & 60fps Rules
- **Floating Pill Dock**: Centered translucent `CircleShape` dock floating `14.dp` above navigation insets; all scrollable screens MUST reserve `bottom = 104.dp`–`108.dp` padding.
- **Dynamic Island Live Ticker**: Compact `20.dp` rounded pill with monospace tabular clocks (`FontFamily.Monospace`); run infinite pulse animation **only** when `liveCount > 0`.
- **60/120fps Performance**: Always use `Modifier.drawWithCache` for `Canvas` backdrops/patterns, `ImageRequest.Builder().size(pxSize).crossfade(false)` for Coil thumbnails, and `contentType` on `LazyColumn` items.
- **Loading Overlay (`SplashIntroOverlay.kt`)**: Keep strictly pure black (`Color.Black`) with only the centered spinning soccer ball.
