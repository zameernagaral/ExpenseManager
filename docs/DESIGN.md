# LedgerLite — Design System (JavaFX 21, single stylesheet `monochrome-ledger.css`)

**Status:** ✅ Direction A (Departure Board) APPROVED 2026-12-09. Use the A column of the token table; Direction B is archived below for reference only.
**Reference notes (linear.app, measured):** Inter Variable, h1 64px / weight 510 / tracking ≈ -0.022em, 1px hairlines at 8% white, nav ≈ 73px. We borrow the hairline + tight-tracking discipline, not the dark theme. Notion/SBB refs: calm grounds, tabular figures, board-style numerals.

## 1. Visual Identity (2-color discipline)
- **Rule:** 1 ground + 1 ink + 1 accent (≤5% of any screen). Greys are tints of ink, not new colors. Red/amber exist ONLY as budget status (`WARNING_80`, `EXCEEDED`), never decoration.
- **Type (all OFL, bundled in `resources/fonts/`, loaded with `Font.loadFont` before the first Scene):**
  - Display: JavaFX CSS has no `letter-spacing`, so the tight (-0.03em) look comes from the font itself: Archivo at its SemiCondensed/Bold cut (bundle `Archivo_SemiCondensed-Bold.ttf`) and 1.1 line height. Do not fake tracking with hacks; verify in `/critique`.
  - Numerals: font must have **tabular figures by default** (JavaFX cannot toggle `tnum`). That is why body is IBM Plex Sans, not Inter.
  - Mono: ONLY for amounts in tables, CSV preview, audit log timestamps (data).
- **Scale (px):** 11 caption · 13 body-small · 14 body · 16 lead · 20 h3 · 28 h2 · 40 h1 · 72 runway numeral. Line height 1.4 body / 1.1 display.
- **Spacing:** 4px grid → `4 8 12 16 24 32 48 64`. Page container max 1120px, centered, 24px side padding.
- **Radii (concentric):** inner = outer − padding. Window card 12 · panel 8 (padding 4 → inner 4) · input/button 6 · chip 4. Never nest a rounded box inside a same-radius box.
- **Surface depth:** hairline `1px` border (`-ink-12`) + one soft shadow only on floating layers (dialogs, toasts): `dropshadow(gaussian, rgba(0,0,0,.10), 24, 0, 0, 8)`. Cards on the page get no shadow.
- **Media:** no stock photos, no bitmap illustrations. Visuals are code-drawn (Runway Strip, charts, `SVGPath` marks). Logo = typographic wordmark `LEDGERLITE`. Fonts: OFL only; licenses copied to `resources/fonts/LICENSES/`.

## 2. Tokens (defined on `.root` as looked-up colors)
| Token | Direction A · Departure Board | Direction B · Ledger Paper |
| :--- | :--- | :--- |
| `-ground` | `#FFFFFF` | `#F6F1E7` |
| `-ground-2` (table stripes, inputs) | `#F7F7F7` | `#EFE8DA` |
| `-ink` | `#111111` | `#1A1A17` |
| `-ink-60` (muted text, ≥4.5:1) | `#5C5C5C` | `#5E584B` |
| `-ink-12` (hairlines) | `#E5E5E5` | `#D9D0BE` |
| `-accent` (primary CTA, active tab underline, runway marker) | `#1D4ED8` | `#1F5D3A` |
| `-status-warn` (text) / (fill) | `#B45309` / `#D97706` | same |
| `-status-over` | `#DC2626` | same |
| Display / body | Archivo (700, tight) / IBM Plex Sans | Newsreader (600) / IBM Plex Sans |
| Data mono | IBM Plex Mono | IBM Plex Mono |
- Contrast: ink on ground ≥ 16:1; ink-60 ≥ 6:1; accent on ground ≥ 6.5:1 (text OK); amber *fill* is 3.2:1 so it is UI-only (≥3:1), amber *text* uses `#B45309` (5:1). Focus ring: 2px `-accent` + 2px ground offset on every focusable node.

## 3. 20-Fix Unslop & 10 UX Laws (build checklist)
- No filler badges, no duplicated labels (tab name = page title only once), no random italics, no emoji icons, no gradient anywhere.
- Group by spacing (24/32px gaps) before adding boxes; max 1 level of bordered container.
- One icon family: 1.5px stroke `SVGPath` set, 16px, only where text is ambiguous (undo, export, import). Everything else is text.
- Optical alignment: numerals right-aligned in columns, labels baseline-aligned with amounts; currency symbol ₹ set at 80% size, same baseline.
- Tables: 40px rows, no vertical rules, hairline between rows, hover = `-ground-2`.
- Doherty: any action >400ms shows state (thin 2px progress line under the navbar, button text → "Exporting…"). Async CSV/backup run on worker threads, results via `Platform.runLater`.
- Von Restorff: exactly one filled `-accent` button per view (`data-vql="primary-button"` as `setId`/`userData`); all others are outline or text.
- Goal-Gradient: budget gauges and the Runway Strip always show "x of y" and days left.
- Fitts: primary button ≥ 36px tall; Hick: ≤ 4 tabs per role. Errors inline under the field, never only in a dialog.
- Reduced motion: JavaFX has no media query → read `app_settings.reduce_motion` (default from OS hint if available); when true, all `Transition`s are skipped and values snap.

## 4. ONE Unified App Shell (Student, Admin, Login)
- `AppShell` = `BorderPane`; top = `TopBar`, center = routed view in a 1120px max-width container. No sidebar anywhere. No hamburger on desktop.
- **TopBar:** 56px tall, `-ground`, 1px `-ink-12` bottom border, no shadow. Left: `LEDGERLITE` wordmark (14px, weight 700, tracking +0.08em as a rare uppercase exception), 24px from edge. Center: text tabs 14px, 24px gaps, active = 2px `-accent` underline sitting on the bottom border. Right: user pill (username · role word, outline, radius 6) + `Sign Out` text button.
- **Student tabs:** Overview · Transactions · Budgets · Analytics. **Admin tabs (same bar, same geometry):** Users · App Settings · Audit Logs · Database. Zero bleed: no cross-role links anywhere; `About` lives in the footer only.
- **Sub-nav (optional):** 40px slim text-tab row under the TopBar for in-page filters (e.g. Users: Active / Inactive); same underline style.
- **Narrow window (<768px, min window 960×640 desktop, but resizable):** tabs collapse into a push-down panel that slides the content down 4 rows; same 56px bar; wordmark and user pill stay.
- **Footer (all views):** 32px, 11px `-ink-60`: `footer_contact` from `app_settings`, Privacy · Terms · About open DB-backed dialogs.
- **Login:** same TopBar (wordmark + About only), centered 400px form, unchecked consent checkbox on Register, 2 outline buttons **Demo Student** / **Demo Admin**, 1 filled **Sign In**.

## 5. Signature Craft: the Monthly Runway Strip
- Full-width ruler at the top of `Overview`: one 1px tick per day of the month (taller tick every 7th), drawn on a `Canvas`/`Region` row, not a chart.
- Left of "today": ticks in `-ink`; right: `-ink-12`. A 2px `-accent` marker sits on today. Spent-vs-allowance bar runs under the ruler; where it passes the pace line it turns `-status-warn` (80%) then `-status-over`.
- Right of the strip: the **₹/day remaining** numeral at 72px, tabular, `split-flap` roll (each digit flips on change, 180ms, `ScaleTransition` on Y, skipped when reduce_motion). This is the ONE curated effect for the app; no others.
- Empty state: strip with no marker and "Set a monthly allowance in Budgets" — never fake numbers.

## 6. Bespoke Section Pattern: Budgets as collapsed hover-expand rows
- Each category = one 56px row: name · `spent / limit` mono · gauge (6px high, radius 3). Hover or keyboard focus expands to 140px showing the last 3 transactions for that category and an inline limit editor. Only one row open at a time. Animation = `Timeline` on `prefHeight`, 160ms, skipped on reduce_motion.
- Charts (Analytics): ink for primary series, `-ink-60` for secondary, `-accent` only to highlight the selected month/series. No default JavaFX palette (override `.default-color0..7` to ink tints), no chart legend duplicates, direct labels on bars.

## 7. Verification Hooks
- Every view root gets `setId("view-<name>")`; primary button `setId("primary-button")` + `getProperties().put("vql","primary-button")`.
- `docs/design/vql.json` defines window sizes, fonts, routes. `VQL_CMD` = `mvn test -Dtest=*UiSmokeTest,*RoleIsolationTest`. Screenshots via `Node.snapshot` into `shots/` (open only during `/build-ui`, `/critique`, or on failure).

## 8. Direction Options
**A — Departure Board (recommended).** Pure white, black ink, one rail-blue accent. Cold, exact, SBB timetable feel; matches PRD's Swiss monochrome and the `#FFFFFF/#111111` acceptance values. Archivo headlines + Plex Sans/Mono. Best contrast and the Runway Strip reads like a station ruler.
**B — Ledger Paper.** Warm paper ground, near-black ink, one forest-green accent. Newsreader serif headlines give an accountant's notebook feel. Softer and more distinctive, but departs from the PRD's stated palette and the green accent sits closer to "safe" budget meaning, so the accent needs care next to status colors.
