---
name: "Kasaku"
description: "Memphis Neo-Pop editorial cashbook system for Indonesian personal and micro-business ledgers on Android."
colors:
  warm-cream-canvas: "#FAF6EE"
  pure-paper: "#FFFFFF"
  warm-parchment: "#F3EEE2"
  obsidian-ink: "#141414"
  slate-muted-ink: "#52505A"
  midnight-canvas: "#131219"
  deep-plum-surface: "#1E1D28"
  raised-plum-surface: "#282636"
  cream-ink-dark: "#FAF6EE"
  lavender-ash-muted: "#A6A3B8"
  plum-graphite-border: "#3F3D52"
  void-shadow-dark: "#08070B"
  marigold-pop: "#FFD23F"
  memphis-teal: "#2EC4B6"
  bright-aqua-teal: "#3CD4C5"
  pop-coral: "#FF6B9D"
  luminous-coral: "#FF7AA8"
  periwinkle-pop: "#7B8CDE"
  soft-periwinkle: "#91A1EC"
  crimson-destructive: "#A81B48"
typography:
  display:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "36px"
    fontWeight: 800
    lineHeight: 1.167
    letterSpacing: "-0.5px"
  headline:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "20px"
    fontWeight: 700
    lineHeight: 1.3
    letterSpacing: "-0.1px"
  title:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "16px"
    fontWeight: 600
    lineHeight: 1.375
    letterSpacing: "0px"
  body:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: 1.429
    letterSpacing: "0px"
  label:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "14px"
    fontWeight: 700
    lineHeight: 1.429
    letterSpacing: "0.1px"
  amount-hero:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "32px"
    fontWeight: 800
    lineHeight: 1.1875
    letterSpacing: "-0.5px"
    fontFeature: "tnum"
  amount-card:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "20px"
    fontWeight: 700
    lineHeight: 1.3
    letterSpacing: "-0.2px"
    fontFeature: "tnum"
  amount-row:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "15px"
    fontWeight: 600
    lineHeight: 1.333
    letterSpacing: "0px"
    fontFeature: "tnum"
  amount-caption:
    fontFamily: "Plus Jakarta Sans, sans-serif"
    fontSize: "12px"
    fontWeight: 500
    lineHeight: 1.333
    letterSpacing: "0px"
    fontFeature: "tnum"
rounded:
  badge-sm: "8px"
  tag-md: "10px"
  row: "12px"
  button: "14px"
  card-sm: "16px"
  card: "18px"
  card-hero: "20px"
  pill: "24px"
  switch: "28px"
  fab: "30px"
  navbar: "32px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "20px"
  nav-clear: "112px"
components:
  button-primary:
    backgroundColor: "{colors.marigold-pop}"
    textColor: "{colors.obsidian-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.button}"
    padding: "12px 20px"
  button-business:
    backgroundColor: "{colors.memphis-teal}"
    textColor: "{colors.obsidian-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.button}"
    padding: "12px 20px"
  button-disabled:
    backgroundColor: "{colors.warm-parchment}"
    textColor: "{colors.slate-muted-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.button}"
    padding: "12px 20px"
  card-surface:
    backgroundColor: "{colors.pure-paper}"
    textColor: "{colors.obsidian-ink}"
    rounded: "{rounded.card}"
    padding: "16px"
  card-hero:
    backgroundColor: "{colors.pure-paper}"
    textColor: "{colors.obsidian-ink}"
    rounded: "{rounded.card-hero}"
    padding: "16px"
  chip-default:
    backgroundColor: "{colors.pure-paper}"
    textColor: "{colors.obsidian-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.pill}"
    padding: "10px 14px"
  chip-selected:
    backgroundColor: "{colors.marigold-pop}"
    textColor: "{colors.obsidian-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.pill}"
    padding: "10px 14px"
  pill-switch:
    backgroundColor: "{colors.pure-paper}"
    textColor: "{colors.slate-muted-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.switch}"
    padding: "3px"
  input-field:
    backgroundColor: "{colors.pure-paper}"
    textColor: "{colors.obsidian-ink}"
    typography: "{typography.body}"
    rounded: "{rounded.button}"
    padding: "12px 14px"
  floating-navbar:
    backgroundColor: "{colors.pure-paper}"
    textColor: "{colors.slate-muted-ink}"
    rounded: "{rounded.navbar}"
    height: "64px"
    padding: "6px"
  fab-add:
    backgroundColor: "{colors.marigold-pop}"
    textColor: "{colors.obsidian-ink}"
    rounded: "{rounded.fab}"
    size: "60px"
---

# Design System: Kasaku

## Overview

**Creative North Star: "The Tactile Stationery Ledger"**

Kasaku turns everyday personal cashflow and Indonesian micro-business bookkeeping into a crisp, high-contrast Memphis Neo-Pop paper ledger. Instead of soft fintech gradients or translucent glass, every surface behaves like heavy cut-paper stationery: warm cream or deep plum grounds, bright geometric ink blocks, uniform `2dp` borders, and hard offset drop shadows that physically depress toward the shadow on tap.

Operate-mode legibility comes first. Financial amounts in Rupiah (`Rp 1.234.567`) carry tabular figures (`tnum`) and heavy weight hierarchy so monthly totals, capital rights, unpaid receivables, and profit splits scan cleanly in a single glance. Dual Light and Dark palettes preserve the exact Memphis energy at night by keeping accent fills luminous while locking foreground ink on every colored block to obsidian (`#141414`).

**Key Characteristics:**
- Tactile cut-paper construction with `2dp` crisp borders and solid `2dp`–`4dp` offset shadows (zero blur).
- Dual-mode personal (`Marigold Pop`) and business (`Memphis Teal`) book identity across switchers, accent stripes, and the floating navigation bar.
- Bundled `Plus Jakarta Sans` across five weights (`400`–`800`) paired with dedicated `tnum` numeric styles.
- Zero emojis anywhere in the interface: custom `2dp` rounded-stroke Canvas geometric vectors (`MemphisVectorIcon`), four-shape category badges (`CategoryGlyph`), and the split-tile `KasakuLogoMark`.
- `48dp` minimum touch targets on every button, chip, switch segment, row action, and navigation item.

## Colors

The palette pairs warm paper neutrals (Light) and deep plum-charcoal neutrals (Dark) with four saturated Memphis Neo-Pop accents whose roles stay semantic across screens.

### Primary
- **Marigold Pop** (`{colors.marigold-pop}`): Primary brand accent, Personal book active state (`Pribadi`), primary action buttons, and default selected filter chips. Identical in Light and Dark modes.
- **Memphis Teal** (`{colors.memphis-teal}` light / `{colors.bright-aqua-teal}` dark): Business book active state (`Usaha`), `Sales` route navbar accent, positive surplus Untung blocks, `Masuk` income badges, `Lunas` paid status, and progress bar fills.

### Secondary
- **Pop Coral** (`{colors.pop-coral}` light / `{colors.luminous-coral}` dark): Expense book mode (`Pengeluaran`), unpaid receivables (`Belum Bayar` / `Baru Pesen`), peak daily expense bar highlight, error banners, destructive actions, and decorative squiggles.
- **Periwinkle Pop** (`{colors.periwinkle-pop}` light / `{colors.soft-periwinkle}` dark): `Transfer` mode, `Draft` queue banner (`DraftInboxScreen`), post-month-end edit badge, month filter chip, and `-Modal` capital outflow tags.

### Tertiary
- **Crimson Destructive** (`{colors.crimson-destructive}`): High-contrast destructive text and icon ink on light surfaces when Pop Coral lacks sufficient text contrast; Dark mode uses `{colors.luminous-coral}` instead.

### Neutral
- **Canvas Ground** (`{colors.warm-cream-canvas}` light / `{colors.midnight-canvas}` dark): Root screen background beneath scrolling `LazyColumn` cards.
- **Card Surface** (`{colors.pure-paper}` light / `{colors.deep-plum-surface}` dark): Primary card, bottom sheet, navbar pill, and default chip container fill.
- **Elevated Sub-Surface** (`{colors.warm-parchment}` light / `{colors.raised-plum-surface}` dark): Inset metric sub-blocks (`Saldo`, `Bagi Untung`, `SalesSummaryMetricBlock`), progress tracks, disabled controls, and bottom-sheet text fields.
- **Primary Ink & Universal On-Accent Ink** (`{colors.obsidian-ink}` light / `{colors.cream-ink-dark}` dark): Body copy, headings, and numeric totals on neutral surfaces. On every filled Memphis accent block (`Marigold Pop`, `Memphis Teal`, `Pop Coral`, `Periwinkle Pop`), text and icon ink stays locked to `{colors.obsidian-ink}` in both Light and Dark themes.
- **Muted Ink** (`{colors.slate-muted-ink}` light / `{colors.lavender-ash-muted}` dark): Secondary labels, timestamps, inactive tab labels, and empty-state hints.
- **Stroke & Offset Shadow** (`{colors.obsidian-ink}` border & shadow in Light / `{colors.plum-graphite-border}` border & `{colors.void-shadow-dark}` shadow in Dark): Structural outline and hard shadow beneath cards, buttons, chips, and geometric badges.

### Named Rules
**The Obsidian-On-Accent Rule.** Filled Memphis accent surfaces (`yellow`, `teal`, `coral`, `periwinkle`) always render foreground text and icons in `#141414` (`onMemphisAccent`) in both Light and Dark modes—never white or theme `ink`.
**The Book-Kind Accent Split Rule.** Screen-level navigation and book switchers bind Personal (`Pribadi`) surfaces to `Marigold Pop` and Business (`Usaha` / `Penjualan`) surfaces to `Memphis Teal`.
**The Semantic Color Key Rule.** Category badges and cost bars resolve strictly through the four named keys (`yellow`, `teal`, `coral`, `periwinkle`) via `resolveAccent`, avoiding ad-hoc hex values inside screens.

## Typography

**Display Font:** Plus Jakarta Sans (bundled TTF `ExtraBold` 800 & `Bold` 700, sans-serif fallback)
**Body Font:** Plus Jakarta Sans (bundled TTF `Regular` 400, `Medium` 500, `SemiBold` 600, sans-serif fallback)
**Label / Numeric Font:** Plus Jakarta Sans with `fontFeatureSettings = "tnum"` on all currency styles

**Character:** Geometric, wide-aperture humanism that keeps Indonesian labels crisp at compact mobile widths while lending bold graphic weight to hero Rupiah figures.

### Hierarchy
- **Display** (`800 ExtraBold`, `36sp` / `42sp` line height, `-0.5sp` tracking; `displayMedium` `30sp` / `36sp`; `displaySmall` `700 Bold`, `24sp` / `30sp`): Large display totals and top-level hero emphasis.
- **Headline** (`800 ExtraBold` `headlineLarge` `24sp` / `30sp`; `700 Bold` `headlineMedium` `20sp` / `26sp`, `-0.1sp`; `headlineSmall` `18sp` / `24sp`): Top-bar screen titles (`Penjualan`, `Riwayat`, `Kotak Draft`, `Edit Transaksi`).
- **Title** (`700 Bold` `titleLarge` `18sp` / `24sp`; `600 SemiBold` `titleMedium` `16sp` / `22sp`; `600 SemiBold` `titleSmall` `14sp` / `20sp`): Card headings, section headers, transaction titles, and buyer names.
- **Body** (`400 Normal` `bodyLarge` `16sp` / `22sp`; `bodyMedium` `14sp` / `20sp`; `500 Medium` `bodySmall` `12sp` / `16sp`): Descriptions, subtitles, notes, and empty-state guidance.
- **Label** (`700 Bold` `labelLarge` `14sp` / `20sp`, `+0.1sp`; `600 SemiBold` `labelMedium` `12sp` / `16sp`, `+0.2sp`; `labelSmall` `11sp` / `14sp`, `+0.2sp`): Buttons, filter chips, navbar tabs, and status badges.
- **Numeric Hero (`amountHero`)** (`800 ExtraBold`, `32sp` / `38sp`, `-0.5sp`, `tnum`): Primary Rupiah balance/expense figure and amount input field.
- **Numeric Card (`amountCard`)** (`700 Bold`, `20sp` / `26sp`, `-0.2sp`, `tnum`): KPI tiles (`Omzet Bulan Ini`, `Hak Modal`, `Surplus Untung`) and sales order totals.
- **Numeric Row (`amountRow`)** (`600 SemiBold`, `15sp` / `20sp`, `tnum`): Transaction rows, partner split rows, and cost breakdown rows.
- **Numeric Caption (`amountCaption`)** (`500 Medium`, `12sp` / `16sp`, `tnum`): Compact chart bar amounts and x-axis day labels.

### Named Rules
**The Tabular Rupiah Rule.** Every Rupiah amount and chart figure uses `MemphisTheme.numericTypography` with `tnum` enabled so digits align vertically across rows, split tables, and live input previews.
**The Sentence-Case Clarity Rule.** Screen titles, section headers, buttons, and chips use natural Indonesian sentence or title case without decorative tracking bloat.

## Layout

Kasaku uses an edge-to-edge single-column vertical feed (`LazyColumn`) anchored to `statusBarsPadding()` and `navigationBarsPadding()` with `16dp` outer horizontal margins and `12dp` top breathing room. Top-level screens (`Home`, `History`, `Sales`, `Settings`) reserve `112dp + navigationBars` bottom `contentPadding` so the last card scrolls clear of the floating pill navbar and detached FAB.

Inside cards, two-column KPI strips and metric pairs (`Pemasukan` / `Saldo`, `Hak Modal` / `Surplus Untung`, `Sudah Bayar` / `Belum Bayar`, `Omzet` / `Belum Bayar`) use `Row` with `IntrinsicSize.Min`, equal `weight(1f)` columns, `fillMaxHeight()`, and `10dp`–`12dp` horizontal gaps so paired blocks stay flush in height. Multi-option selectors (`FlowRow` for categories, wallets, variants, and filters) wrap naturally with `8dp` horizontal and vertical spacing.

**Spacing Rhythm:**
- **4dp** (`{spacing.xs}`): Tight label-to-value gaps and badge row spacing.
- **8dp** (`{spacing.sm}`): Chip wraps, chart bar spacing, and icon-to-label button spacing.
- **12dp** (`{spacing.md}`): Paired sub-block gaps, card-row internal vertical padding, and sticky bottom-bar padding.
- **14dp–16dp** (`{spacing.lg}`): Primary `LazyColumn` vertical card cadence (`14dp`–`16dp`) and default `MemphisCard` padding (`16dp`).
- **20dp** (`{spacing.xl}`): Bottom sheet horizontal padding and `MemphisButton` horizontal padding.

### Named Rules
**The 48dp Touch Floor Rule.** Every interactive card, chip, pill-switch tab, icon button, and bottom-bar tab enforces `defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)` (or `48dp` height on full-width actions).
**The Intrinsic Pair Parity Rule.** Side-by-side financial summary blocks always pair inside `Row(Modifier.height(IntrinsicSize.Min))` with `fillMaxHeight()` so uneven label wrapping never produces mismatched card bottoms.

## Elevation & Depth

Depth is strictly tactile and zero-blur: surfaces sit above an opaque hard offset silhouette shifted down-right by `1dp` to `4dp` (`memphisHardBorderAndShadow`), paired with a `2dp` perimeter stroke. There are no ambient Gaussian shadows, elevation tints, or frosted glass blurs.

Interactive elements (`MemphisCard` when clickable, `MemphisButton`, `MemphisChip`, and the floating `+` FAB) compress on press by translating the foreground layer `0.75 * shadowOffset` down and right over `120ms` (`tween(120)`), snapping immediately without animation when system `ANIMATOR_DURATION_SCALE == 0f`.

### Shadow Vocabulary
- **Subtle Offset (`1dp`)**: Unselected `MemphisChip` resting state (`1dp` down-right solid shadow).
- **Compact Offset (`2dp`)**: Selected `MemphisChip`, `MemphisPillSwitch` track, `HomeTransactionRow`, `MemphisBarChart` bars, `CategoryGlyph`, and `KasakuLogoMark` tile (`2dp` down-right solid shadow).
- **Standard Offset (`3dp`)**: Default `MemphisCard`, `MemphisButton`, `DraftQueueBanner`, `SalesOrderCard`, and `AmountInputCard` (`3dp` down-right solid shadow).
- **Floating / Hero Offset (`4dp`)**: `PersonalHeroCard`, `BusinessHeroCard`, `EmptyBusinessSetupCard`, `MemphisFloatingNavBar` pill track, and the `60dp` circular `+` FAB (`4dp` down-right solid shadow).

### Named Rules
**The Hard-Offset Zero-Blur Rule.** Never apply blurred elevation shadows (`shadowElevation` or soft drop-shadows); all lift is drawn as an unblurred `drawRoundRect` / `drawPath` silhouette offset equally in X and Y.
**The Press-Into-Shadow Rule.** Clickable Memphis primitives animate `0.75 * shadowOffset` toward the shadow over `120ms` on press (`0ms` when reduced motion is active), giving physical button travel without shifting layout bounds.

## Shapes

The system contrasts generous rounded rectangles (`14dp`–`32dp` radii) against crisp `2dp` borders and sharp geometric accent motifs:
- **Container Hierarchy:** `8dp` (`TransactionRowBadge`), `10dp` (`SalesOrderCard` status badge, `DraftQueueBanner` icon tile), `12dp` (settings rows, inline card CTAs), `14dp` (`MemphisButton`, `StatSubBlock`, `OutlinedTextField`, top-bar icon buttons), `16dp` (KPI & list cards), `18dp` (standard `MemphisCard`), `20dp` (hero & empty-state cards), `24dp`–`28dp` (`MemphisChip`, `MemphisPillSwitch`), `30dp`–`32dp` (floating pill navbar & circular FAB).
- **Hero Ornamentation:** Hero and feature-empty cards support an `8dp` full-bleed top `accentStripeColor` separated by a `2dp` border line, plus an optional `3x3` corner halftone dot matrix (`2dp` dot radius, `7dp` grid gap, `28%` alpha or accent hue).
- **Section Dividers (`MemphisSquiggle`):** Screen headers and chart cards use `2dp` rounded-cap sine waves (`3dp` amplitude, `18dp` wavelength) or optional zig-zag paths instead of hairline `1dp` dividers.
- **Category Geometry (`CategoryGlyph`):** Categories map onto four outer container silhouettes—Circle, Rounded Square, Triangle, and Diamond—each rendered with a `2dp` border, `2dp` offset shadow, and a `48%`-scaled `MemphisVectorIcon`.
- **Brand Mark (`KasakuLogoMark` & Launcher):** A diagonally split Warm Cream (`#FAF6EE`) / Marigold Pop (`#FFD23F`) rounded tile with a `2dp` diagonal ink divider, framing a folded Memphis Teal (`#2EC4B6` / `#3CD4C5`) wallet, peeking Marigold coin, and Pop Coral (`#FF6B9D`) clasp dot.

### Named Rules
**The Four-Shape Category Rule.** Category badges rotate across Circle, Rounded Square, Triangle, and Diamond silhouettes (`shapeForCategoryKey`) so categories remain distinguishable by form as well as color.
**The Custom Stroke Icon Rule.** All icons render through `MemphisVectorIcon` on a `24x24` Canvas grid with `2dp` rounded-cap, rounded-join strokes—never Material filled icon packs or Unicode emojis.

## Components

### Buttons (`MemphisButton`)
Tactile pill-cornered action blocks (`14dp` radius, `2dp` border, `3dp` offset shadow) that depress `2.25dp` on press.
- **Shape:** Rounded rectangle (`{rounded.button}`, `14dp`), `2dp` border, minimum `48dp` height (`48dp x 48dp` min bounds).
- **Primary:** `{colors.marigold-pop}` fill with `{colors.obsidian-ink}` `labelLarge` text and `12dp 20dp` padding (`{components.button-primary}`).
- **Business / Positive:** `{colors.memphis-teal}` fill with `{colors.obsidian-ink}` text (`{components.button-business}`).
- **Press / Disabled:** Press translates foreground `0.75 * shadowOffset` (`120ms`). Disabled state switches container to elevated surface (`{colors.warm-parchment}` / `{colors.raised-plum-surface}`), text to muted ink, border to `50%` alpha, and shadow to `40%` alpha.
- **Compact Icon Action:** Square `48dp x 48dp` rounded (`14dp`) container with `2dp` border (no offset shadow) used for top-bar Back and Edit-Delete buttons.

### Chips (`MemphisChip`)
Selectable rounded pills (`24dp` radius, `2dp` border) used for filters (`Semua`, `Belum Bayar`, `Lunas`), month toggles, wallet/book/partner pickers, and `+ Tambah` inline triggers.
- **Style:** `14dp` horizontal by `10dp` vertical padding, `48dp` minimum height, `6dp` spacing for optional leading icon, `labelLarge` single-line text.
- **State:** Unselected sits on `{colors.pure-paper}` (or Dark surface) with `1dp` shadow and `SemiBold` weight; selected fills with semantic accent (`yellow`, `teal`, `coral`, `periwinkle`), `#141414` ink, `2dp` shadow, and `Bold` weight.

### Cards (`MemphisCard`)
Versatile cut-paper container (`18dp` default radius, `16dp`–`20dp` variants, `2dp` border, `3dp` default / `4dp` hero shadow).
- **Corner Style:** `16dp` for list/KPI items, `18dp` standard, `20dp` hero/onboarding cards.
- **Background:** Theme `surface` by default, or semantic accent (`periwinkle` for Draft banner, `coral` when unpaid receivables > 0 or error banner).
- **Shadow Strategy:** `2dp` on dense list rows, `3dp` standard, `4dp` on hero cards.
- **Border & Ornament:** `2dp` solid perimeter stroke, optional `8dp` top color stripe + `2dp` divider, optional `3x3` top-right dot grid.
- **Internal Padding:** `16dp` default (`14dp` on KPI/Sales cards, `14dp x 12dp` on transaction rows).

### Inputs / Fields (`OutlinedTextField` & `AmountInputCard`)
Clear, high-contrast entry fields anchored by `2dp` borders (`memphisTextFieldColors`).
- **Style:** `OutlinedTextField` with `14dp` radius (`12dp` inside dense `PurchaseItems` sub-rows), neutral `surface` or `surfaceElevated` background, and solid `border` color in both focused and unfocused states.
- **Hero Amount Field:** `BasicTextField` inside an inset `14dp` rounded `surfaceElevated` well with a `2dp` border, muted `"Rp"` prefix (`amountCard`), and `amountHero` (`32sp` `800` `tnum`) input text.
- **Error:** Border shifts to `{colors.pop-coral}` (`colors.coral`) with inline bold error caption below.

### Navigation (`MemphisFloatingNavBar` & `MemphisPillSwitch`)
- **Floating Pill Navbar:** Bottom-pinned row (`16dp` horizontal, `12dp` bottom + `navigationBarsPadding()`) pairing a `64dp`-tall `32dp`-radius pill container (`4dp` shadow, `2dp` border, `6dp` inner padding) with a detached `60dp` circular `+` FAB (`10dp` gap, `4dp` shadow). Four equal tabs (`Home`, `History`, `Jualan`, `Setelan`) highlight active state with a `26dp`-radius fill in `effectiveAccentColor` (`Marigold Pop` for Personal, `Memphis Teal` for Business or `Sales` route), `2.2dp` icon stroke, `ExtraBold` `11sp` label, and `#141414` ink.
- **Book-Kind Pill Switch (`MemphisPillSwitch`):** `28dp`-radius outer track (`2dp` border, `2dp` shadow, `3dp` padding) housing `48dp`-min-height `24dp`-radius segments (`Pribadi` in `Marigold Pop`, `Usaha` in `Memphis Teal`, or 3-way transaction type `Pengeluaran` / `Pemasukan` / `Transfer`). Selected pill adds an inner `2dp` border and `ExtraBold` `#141414` ink.

### Signature Data & Brand Components
- **`MemphisBarChart`:** `128dp`–`132dp` vertical columns (`76%` slot width, `6dp` radius, `2dp` border, `2dp` offset shadow, minimum `6%` height bar) over a `2dp` solid baseline, encoding peak expense day in `coral`, today in `yellow`, and standard days in `teal`, with `amountCaption` (`tnum`) top & bottom labels.
- **`MemphisPieChart`:** `146dp` interactive Donut Chart (`2dp` dark outlines, `3dp` hard offset shadow, animated sweep entrance) grouping top categories + `Lainnya` alongside tappable geometric legend pills and `AnimatedRupiahText` center callout.
- **`MemphisProgressBar`:** `14dp`–`16dp` pill track (`2dp` border) with a clipped solid accent fill and a vertical `2dp` border cap separating filled and empty track regions.

## Motion Grammar (v0.3)

Kasaku pairs tactile press compression with 120Hz-ready, sequential Material 3 navigation choreography (`MainActivity.enableHighRefreshRate()`, GPU `graphicsLayer` transforms on `MemphisFloatingNavBar` & `MemphisPillSwitch`). Every animation checks `rememberReducedMotion()` (`ANIMATOR_DURATION_SCALE == 0f`), falling back cleanly to `snap()` or `90ms` fade transitions.

- **Sliding Pill Indicator (`MemphisFloatingNavBar`):** Active tab fill (`26dp` radius) translates on the GPU via `graphicsLayer { translationX }` (`spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)`), over a vertical canvas fade scrim (`KasakuNavHost`) so scrolled cards fade cleanly behind the pill without clipping awkwardly above the system navigation bar (`128dp + navigationBars` bottom clearance).
- **Menu-Specific Icon Micro-Motions (`MemphisNavTabIcon`):** Selecting a top-level destination triggers a signature micro-motion:
  - `Home`: buoyant pop (`scale 1.18f`, `translationY -3dp` then spring settle).
  - `History`: clock-rewind swing (`rotationZ -42deg` then spring back to `0deg`).
  - `Sales`: storefront bell shake (`-12deg -> +10deg -> -4deg -> 0deg`).
  - `Settings`: gear quarter-turn (`+60deg` then spring settle to `0deg`).
- **Route & State Transitions (`KasakuNavHost` & `MemphisMotion`):** Follows Material 3 sequential transition taxonomy (`MemphisMotionSpecs` with `EmphasizedDecelerate` / `EmphasizedAccelerate`, exit `80ms` before enter `200ms` + `SizeTransform(clip = true)` so swapping form labels never double or overlap):
  - **Fade Through (`memphisFadeThroughEnter` / `Exit`)**: Unrelated top-level tabs (`Home`, `History`, `Sales`, `Settings`) and `CapitalEffectPreviewCard`.
  - **Shared Axis X (`memphisSharedAxisXEnter` / `Exit`)**: Hierarchical pushes (`Drafts`, `MonthDetail`, `ReviewImport`) and book-kind switches.
  - **Shared Axis Y (`memphisSharedAxisYEnter` / `Exit`)**: Modal `TxForm` entry and Expense/Transfer mode switches in `TransactionFormScreen`.
  - **Tactile Component Micro-Motion**: `MemphisPillSwitch` slides a GPU spring thumb (`dampingRatio = 0.74f`), `MemphisBarChart` grows bars with a staggered spring entrance, `MemphisProgressBar` interpolates fills smoothly, `MemphisChip` & `AmountInputCard` give a subtle `1.035x`–`1.05x` pop, `AnimatedRupiahText` counts numeric totals (`320ms`), `SalesOrderCard` animates status badge colors, and `LazyColumn` list items use `Modifier.animateItem()`.

## Android Home Screen Widgets (v0.3)

Three dark-plum (`#1E1D28`, `2dp` `#3F3D52` stroke) Home Screen Widgets in `id.kasaku.app.widget` (`KasakuQuickActionWidgetProvider`, `KasakuDailyChartWidgetProvider`, `KasakuPieDashboardWidgetProvider`) render Canvas-backed 7-day bar charts, Donut Pie charts, and mini sparklines alongside one-tap **Scan Struk** (`EXTRA_OPEN_SCAN`) and **+ Tulis** (`EXTRA_OPEN_ADD_TX`) deep-links into `MainActivity`.

## Bilingual Architecture (v0.2)

All UI copy, status banners, validation messages, and localized dates switch live between **Bahasa Indonesia (`AppLanguage.ID`)** and **English (`AppLanguage.EN`)** via `KasakuStrings` provided through `MemphisTheme.strings`, backed by DataStore preferences (`AppPreferenceStore`) and localized date/month formatters (`IndonesianFormatters`).

## Capture, OCR, Notification & Self-Update Surfaces (v0.2)

- **Quick Capture & Direct Form OCR (`DraftInboxScreen` & `TransactionFormScreen`):** Three tactile quick-capture tiles (`Foto Struk` / `Photo`, `Screenshot`, `Ketik` / `Type`) in Draft Inbox, plus a compact direct OCR/Gemini scan bar right inside `Add Transaction` (`TransactionFormScreen`). Single-candidate scans auto-fill amount, merchant, wallet/book, category, and business `PurchaseItems` in-place; multi-candidate screenshots route to `ReviewImportScreen`.
- **Import Review (`ReviewImportScreen`):** Displays extracted transaction candidates with an `AI Gemini` vs `OCR Lokal` provider badge, duplicate warning pill (`Mungkin dobel`), editable merchant/amount/book/wallet/category controls, and batch `Simpan Draft` or `Konfirmasi Pilihan` actions.
- **Collapsible Accordions, Swipe CRUD & Self-Updater (`SettingsScreen`):** Every settings category renders inside a collapsed-by-default `MemphisAccordionCard` with summary pills and chevron rotation (`0deg -> 90deg`). Books, Wallets, Partners, Categories, and Sale Variants support `MemphisSwipeActionRow` (**Swipe Left** -> confirmation delete with last-item/partner guards; **Swipe Right** -> Archive / Reactivate on Wallets and Categories). Includes **App Self-Update** (`v0.2.0`) supporting GitHub Releases `/releases/latest` or private LAN/Tailscale `version.json`, SHA-256 verification, `MemphisProgressBar` progress, and `FileProvider` APK install.
- **Gemini Keystore & Auto-Notification Card (`SettingsScreen`):** Stores user-supplied Gemini API keys encrypted in Android Keystore (`GeminiKeyStore`) with explicit connection testing; pairs with `NotificationSettingsCard` for `NotificationListenerService` permission status, Android 13+ `POST_NOTIFICATIONS` + Restricted Settings guide, bank/e-wallet app allowlist chips, 2-draft simulation (`Pribadi` / `Jualan` / `Buka` quick actions), and a 30-day retained notification log viewer.

## Do's and Don'ts

### Do:
- **Do** use `MemphisTheme.colors` and `MemphisTheme.numericTypography` (`tnum`) for all surfaces, ink, and Rupiah amounts so Light and Dark modes stay synchronized.
- **Do** lock text and icon ink to `#141414` (`onMemphisAccent`) on every filled Memphis accent block (`yellow`, `teal`, `coral`, `periwinkle`) in both Light and Dark themes.
- **Do** enforce `48dp` minimum hit targets, `112dp + navigationBars` bottom scroll clearance on top-level `LazyColumn` feeds, and `rememberReducedMotion()` support on press animations.
- **Do** render every icon and brand mark via `MemphisVectorIcon`, `CategoryGlyph`, or `KasakuLogoMark` with `2dp` rounded strokes.

### Don't:
- **Don't** introduce blurred elevation shadows, glassmorphism, or pastel color gradients anywhere in the interface.
- **Don't** place emojis or third-party filled icon packs in UI labels, categories, or navigation items.
- **Don't** set white (`#FFFFFF`) or light cream (`#FAF6EE`) text on top of `Marigold Pop`, `Memphis Teal`, `Pop Coral`, or `Periwinkle Pop` fills.
- **Don't** break `IntrinsicSize.Min` parity on paired financial cards or allow currency strings to wrap across lines (`maxLines = 1`).
