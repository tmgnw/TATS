# TATS Design Direction

Reading this as: Precision macOS-inspired native desktop QA automation utility for technical and non-technical testers, in a Monochrome-First Developer Utility visual language (light mode primary + mirrored dark mode), dial ENERGY 1 / RHYTHM 2 / MOTION 1.

## Dials

- **ENERGY 1 (Calm):** High-density, 95% monochrome desktop ergonomics built for long-session focus without visual noise or oversized SaaS padding.
- **RHYTHM 2 (Balanced):** Crisp structural separation via 1px hairlines between `#F8F8FA` navigation sidebar, `44px` breadcrumb header, inline scope bar, `#FFFFFF` primary workspace, and tabbed bottom inspector.
- **MOTION 1 (Calm):** Instant crisp hover, active, and focus feedback only. No decorative animations, pulses, or floating shadows.

## Color System (95% Monochrome + Surgical Accents)

All foreground/background text pairings verified against WCAG 2.x AA (>= 4.5:1 normal text). Note: caption/helper gray uses `#6E6E73` (5.07:1 on `#FFFFFF`, 4.78:1 on `#F8F8FA`) instead of `#8E8E93` (3.26:1) so every 11px-12px label stays strictly WCAG AA compliant while preserving the exact quiet macOS neutral look.

### Light Mode (Primary)

| Token | Hex | Role | Verified Contrast |
|---|---|---|---|
| Workspace | `#FFFFFF` | Primary content pane, tables, editors, inputs | `#141414` on `#FFFFFF` = 18.42:1 |
| Sidebar | `#F8F8FA` | Left navigation rail (`220px`) | `#141414` on `#F8F8FA` = 17.36:1 |
| Active Surface | `#EFEFF2` | Selected nav items, list cards, hover fills (`8px` radius, 0 border/shadow) | `#141414` on `#EFEFF2` = 16.08:1 |
| Divider | `#ECECEF` | Vertical sidebar & `44px` header hairline dividers | Structural hairline |
| Row Hairline | `#F0F0F3` | Delicate inner row separators | Structural hairline |
| Input Border | `#E2E2E6` | Compact white inputs, selects, outline buttons (`6px` radius) | Crisp control edge |
| Text Primary | `#141414` | Primary ink, active breadcrumbs, primary monochrome CTA fill | 18.42:1 on `#FFFFFF` |
| Text Secondary | `#6B6B70` | Secondary copy, paths, muted breadcrumbs | 5.30:1 on `#FFFFFF`, 4.62:1 on `#EFEFF2` |
| Text Helper | `#6E6E73` | Captions, sidebar group headers, helper text (AA-safe neutral) | 5.07:1 on `#FFFFFF`, 4.78:1 on `#F8F8FA` |
| Icon Default | `#7A7A82` | Default 14-16px `1.5px` monoline outline icons (`#141414` active/hover) | Visual icon cue |
| Accent Indigo | `#3B4CCA` | Surgical accent for active toggles/checked controls only | `#FFFFFF` on `#3B4CCA` = 6.83:1 |
| Accent Crimson | `#DC2626` | Surgical live recording indicator (`6px` dot / active record) & destructive cues | `#FFFFFF` on `#DC2626` = 4.83:1 |
| Accent Emerald | `#15803D` | Surgical passed status indicator only | `#15803D` on `#FFFFFF` = 5.02:1 |

### Dark Mode (Mirrored Monochrome Toggle)

| Token | Hex | Role |
|---|---|---|
| Workspace | `#141416` | Primary dark workspace |
| Sidebar | `#0F0F11` | Left navigation rail |
| Active Surface | `#222226` | Selected nav items & list rows |
| Divider | `#27272B` | Structural hairlines |
| Input Border | `#34343A` | Compact dark input/button borders |
| Text Primary | `#EDEDEF` | Primary ink |
| Text Secondary | `#A1A1AA` | Muted metadata & captions |
| Accent Indigo | `#5B6CE6` | Active toggles/checked controls |
| Accent Crimson | `#EF4444` | Live recording indicator |
| Accent Emerald | `#22C55E` | Passed status indicator |

## Typography, Density & Iconography

- **UI Sans:** `Geist Sans`, `Inter`, `Segoe UI`, `-apple-system`, `SansSerif`.
- **Technical Mono:** `Geist Mono`, `JetBrains Mono`, `Cascadia Mono`, `Consolas`, `Monospaced` (strictly for XPaths, URLs/paths, script previews, HTTP bodies, run logs, shortcut keycaps `/`, and timestamps).
- **Compact Desktop Scale:** Breadcrumb/pane titles `13-14px` semibold, sidebar/labels `13px`, inputs/helpers `12px`, group headers/mono metadata `11px`. Controls strictly `28px-32px` tall, `6px` radius (`8px` active nav/list rows).
- **Iconography:** Unified `14-16px` geometric monoline outline icons (`1.5px` stroke, rounded caps, `8px` icon-text gap), zero filled colorful icons or emojis.

## R-31 Design Decisions

- **Pure white `#FFFFFF` workspace + `#F8F8FA` sidebar + `#EFEFF2` borderless selection:** Eliminates visual noise and box-in-box clutter so dense test steps and HTTP payloads stay scannable for hours.
- **95% monochrome chrome with surgical `#3B4CCA` (toggles) and `#DC2626` (live recording only):** Keeps attention on test data and status rather than colorful buttons competing for focus.
- **High-density `28px-32px` controls & `44px` breadcrumb headers:** Preserves maximum vertical screen real estate for recorded steps, logs, and API responses like a native desktop tool.
- **Uniform `1.5px` monoline icons (`#7A7A82` default, `#141414` active):** Gives every window one cohesive, restrained desktop signature without decorative emoji.
