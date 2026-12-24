# UI theme: Material 3 Expressive roles

Ticket 218 (#417). The app theme wraps `MaterialExpressiveTheme` (material3 1.5.0) in `SadadTheme` (`app/src/main/kotlin/com/sadad/app/ui/theme/SadadTheme.kt`). It takes the light or dark scheme from the system setting or the owner's theme preference. There is no dynamic (wallpaper) colour.

## Rules

- **No colour literal outside the theme.** Every colour is a role of `MaterialTheme.colorScheme`. A hex value lives only in `ui/theme/`: the default palette and the sync dots in `SadadTheme.kt`, the owner's other palettes in `Palettes.kt`.
- **`outline` ≥ 3:1** on `surface` and every surface container step, for field and switch borders. `outlineVariant` is weaker, for dividers and decorative lines only.
- **Contrast as built:** `onSurface` and `onSurfaceVariant` text is ≥ 7:1 on `surface` and every container step (≥ 4.5:1 on `surfaceVariant`, `surfaceBright` and `surfaceDim`); the colour roles (`primary`, `error`, `tertiary` as text, and every `on*` pair) are ≥ 4.5:1.
- **Quick add keypad:** neutral keys (`surfaceContainerHigh`), digits in `onSurface`, «+» and «⌫» in `primary`. The save button is the only filled accent button; the checked debt/payment toggle is `secondaryContainer`.
- `ThemeRolesTest` pins every value below and checks these thresholds.

## Money roles

| Meaning | Text | Fill |
| --- | --- | --- |
| «دين» (the person owes the store) | `error` | `errorContainer` with `onErrorContainer` |
| «رصيد» (the store holds the person's money, drawn with «+») | `tertiary` (teal) | `tertiaryContainer` with `onTertiaryContainer` |
| «مسدد» (settled) | `onSurfaceVariant` | none |

A warning, such as the offline banner, never uses a money role.

## Shape, type, motion

- Shapes: stock `Shapes()`. The components bring the Expressive shapes: pill buttons, 20dp cards, 28dp dialogs, 16dp FAB.
- Type: stock M3 `Typography()` in the system face, all 30 styles, the Emphasized ones included, with `fontFeatureSettings = "tnum"`. The Quick Add amount and the Contact page's balance (`HeroBox`) use `displayMedium`. Home's labels are bold (`bold()` in `SadadTheme.kt`, because the Arabic face has no Medium), and its one total in the card uses `displayLargeEmphasized` and shrinks to stay on one line.
- Motion: `MotionScheme.expressive()`. Compose reads the system "remove animations" setting (animator duration scale) as a `MotionDurationScale`. At 0 the animations end at once (`MotionTest`).

## Roles

Both schemes are Material Theme Builder's standard-contrast light and dark from the Sadad greens (source `#12512E`, tertiary `#005B66`), chosen 2026-12-20. They replace the canvas prompt's high-contrast green, whose dark scheme had pale containers and pure white text that glared at night. `surfaceTint` is transparent and `scrim` is black.

Consequences: light `primaryContainer` is pale green with dark green text, so the Contact page's hero and the avatar circles are pale in light mode and dark green in dark mode. Home's card is solid `primary` with `onPrimary`. Neither `onSurface` is pure black or pure white.

| Role | Light | Dark |
| --- | --- | --- |
| `primary` | `#2E6A44` | `#96D5A6` |
| `onPrimary` | `#FFFFFF` | `#00391C` |
| `primaryContainer` | `#B1F1C1` | `#11512E` |
| `onPrimaryContainer` | `#11512E` | `#B1F1C1` |
| `secondary` | `#4F6353` | `#B6CCB9` |
| `onSecondary` | `#FFFFFF` | `#223527` |
| `secondaryContainer` | `#D2E8D4` | `#384B3C` |
| `onSecondaryContainer` | `#384B3C` | `#D2E8D4` |
| `tertiary` | `#3A646F` | `#A2CEDA` |
| `onTertiary` | `#FFFFFF` | `#023640` |
| `tertiaryContainer` | `#BEEAF6` | `#214C57` |
| `onTertiaryContainer` | `#214C57` | `#BEEAF6` |
| `error` | `#BA1A1A` | `#FFB4AB` |
| `onError` | `#FFFFFF` | `#690005` |
| `errorContainer` | `#FFDAD6` | `#93000A` |
| `onErrorContainer` | `#93000A` | `#FFDAD6` |
| `surface` | `#F6FBF3` | `#101510` |
| `onSurface` | `#181D18` | `#DFE4DC` |
| `surfaceVariant` | `#DDE5DB` | `#414942` |
| `onSurfaceVariant` | `#414942` | `#C0C9BF` |
| `inverseSurface` | `#2C322D` | `#DFE4DC` |
| `inverseOnSurface` | `#EDF2EB` | `#2C322D` |
| `inversePrimary` | `#96D5A6` | `#2E6A44` |
| `surfaceContainerLowest` | `#FFFFFF` | `#0A0F0B` |
| `surfaceContainerLow` | `#F0F5ED` | `#181D18` |
| `surfaceContainer` | `#EAEFE8` | `#1C211C` |
| `surfaceContainerHigh` | `#E5EAE2` | `#262B27` |
| `surfaceContainerHighest` | `#DFE4DC` | `#313631` |
| `surfaceDim` | `#D7DBD4` | `#101510` |
| `surfaceBright` | `#F6FBF3` | `#353A35` |
| `outline` | `#717971` | `#8B938A` |
| `outlineVariant` | `#C0C9BF` | `#414942` |

## Contrast

WCAG 2 ratios, computed from the hex values.

| Pair | Light | Dark |
| --- | --- | --- |
| `onPrimary` on `primary` | 6.44:1 | 7.72:1 |
| `onPrimaryContainer` on `primaryContainer` | 7.24:1 | 7.24:1 |
| `onSecondary` on `secondary` | 6.48:1 | 7.67:1 |
| `onSecondaryContainer` on `secondaryContainer` | 7.25:1 | 7.25:1 |
| `onTertiary` on `tertiary` | 6.50:1 | 7.72:1 |
| `onTertiaryContainer` on `tertiaryContainer` | 7.28:1 | 7.28:1 |
| `onError` on `error` | 6.46:1 | 7.72:1 |
| `onErrorContainer` on `errorContainer` | 7.24:1 | 7.24:1 |
| `onSurface` on `surface` | 16.30:1 | 14.31:1 |
| `onSurfaceVariant` on `surfaceContainerHighest` | 7.21:1 | 7.25:1 |
| `inverseOnSurface` on `inverseSurface` | 11.55:1 | 10.16:1 |
| `inversePrimary` on `inverseSurface` | 7.72:1 | 4.99:1 |
| `outline` on `surface` | 4.28:1 | 5.84:1 |
| `outline` on `surfaceContainerLowest` | 4.49:1 | 6.11:1 |
| `outline` on `surfaceContainerLow` | 4.06:1 | 5.41:1 |
| `outline` on `surfaceContainer` | 3.85:1 | 5.17:1 |
| `outline` on `surfaceContainerHigh` | 3.68:1 | 4.56:1 |
| `outline` on `surfaceContainerHighest` | 3.48:1 | 3.90:1 |
| `error` on `surfaceContainerHighest` | 5.00:1 | 7.26:1 |
| `tertiary` on `surfaceContainerHighest` | 5.03:1 | 7.27:1 |
| `primary` on `surfaceDim` (lowest text pair) | 4.59:1 | 10.88:1 |
| `primary` on `surfaceVariant` | 5.00:1 | 5.48:1 |
| `outlineVariant` on `surface` | 1.62:1 | 1.98:1 |

## `sadadBrand`

Only what has no Material slot; new code reads `MaterialTheme.colorScheme`.

| Field | Value |
| --- | --- |
| `isDark` | whether the dark scheme is on |
| `onHero` | ink on the hero: light `onPrimaryContainer`, dark white |
| `syncPending`, `syncOffline` | the sync dot: literals in `SadadTheme.kt` |

`StyleScanTest` fails on a `Color(0x` outside `ui/theme/` and on any shadow modifier.

## Components

- `SadadButton` wraps `Button` (PRIMARY, DANGER), `FilledTonalButton` (SOFT), `OutlinedButton` (SURFACE) and `TextButton` (TEXT). It passes `ButtonDefaults.*Colors` from the roles above and one shape, `SadadButtonShape` (12 dp), until the screen tickets move to the stock pill. Press feedback is the M3 ripple; there is no press scale.
- `SadadPanel` is an `OutlinedCard` on `surfaceContainerLowest` with an `outlineVariant` border.
- `StickyActions` is a `Surface` on `surfaceContainerLowest`.
- `UndoSnackbar` is a stock `Snackbar`; its action inks in `SnackbarDefaults.actionColor` (`inversePrimary`).
