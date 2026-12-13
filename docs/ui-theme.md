# UI theme: Material 3 Expressive roles

Ticket 218 (#417). The app theme wraps `MaterialExpressiveTheme` (material3 1.5.0) in `SadadTheme` (`app/src/main/kotlin/com/sadad/app/ui/theme/SadadTheme.kt`). It takes the light or dark scheme from the system setting or the owner's theme preference. There is no dynamic (wallpaper) colour.

## Rules

- **No colour literal outside the theme.** Every colour is a role of `MaterialTheme.colorScheme`. A hex value lives only in `SadadTheme.kt`.
- **`outline` ≥ 3:1** on `surface` and every surface container step, for field and switch borders. `outlineVariant` is weaker, for dividers and decorative lines only.
- **Every `on*` pair ≥ 4.5:1.** The money roles are also ≥ 4.5:1 as text on `surface` and every container step.
- `ThemeRolesTest` pins every value below and checks these thresholds.

## Money roles

| Meaning | Text | Fill |
| --- | --- | --- |
| «عليه» (the person owes the store) | `error` | `errorContainer` with `onErrorContainer` |
| «له» (the store holds the person's money) | `tertiary` (teal) | `tertiaryContainer` with `onTertiaryContainer` |
| «مسدد» (settled) | `onSurfaceVariant` | none |

A warning, such as the offline banner, never uses a money role.

## Shape, type, motion

- Shapes: stock `Shapes()`. The components bring the Expressive shapes: pill buttons, 20dp cards, 28dp dialogs, 16dp FAB.
- Type: stock M3 `Typography()` in the system face, all 30 styles, the Emphasized ones included, with `fontFeatureSettings = "tnum"`. Large money figures use `displayMedium`.
- Motion: `MotionScheme.expressive()`. Compose reads the system "remove animations" setting (animator duration scale) as a `MotionDurationScale`. At 0 the animations end at once (`MotionTest`).

## Roles

The values are the canvas prompt's high-contrast green, with two changes. `outlineVariant` is weaker than `outline`. The prompt leaves out `tertiary`, `onTertiary`, `onSecondary`, `surfaceVariant`, `surfaceContainerLowest`, `surfaceDim` and `surfaceBright`, so these are set here, and no baseline purple shows through. `background` equals `surface`, `surfaceVariant` equals `surfaceContainerHighest`, `surfaceTint` is transparent and `scrim` is black.

Forced consequences: light `primaryContainer` is dark green with white text, so the hero, the tonal FAB and the avatar circles are dark in light mode. Light `onSurface` is pure black.

| Role | Light | Dark |
| --- | --- | --- |
| `primary` | `#00391C` | `#C6FED6` |
| `onPrimary` | `#FEFFFE` | `#000000` |
| `primaryContainer` | `#12512E` | `#96D5A9` |
| `onPrimaryContainer` | `#FEFFFE` | `#000000` |
| `secondary` | `#243429` | `#E1F6E7` |
| `onSecondary` | `#FEFFFE` | `#000000` |
| `secondaryContainer` | `#3A4B3F` | `#B7CBBD` |
| `onSecondaryContainer` | `#FEFFFE` | `#000000` |
| `tertiary` | `#005B66` | `#9EE2EC` |
| `onTertiary` | `#FFFFFF` | `#000000` |
| `tertiaryContainer` | `#1E4D54` | `#9FCFD6` |
| `onTertiaryContainer` | `#FEFFFF` | `#000000` |
| `error` | `#B3261E` | `#F2B8B5` |
| `onError` | `#FFFFFF` | `#601410` |
| `errorContainer` | `#F9DEDC` | `#8C1D18` |
| `onErrorContainer` | `#410E0B` | `#F9DEDC` |
| `surface` | `#F5FBF6` | `#101411` |
| `onSurface` | `#000000` | `#FEFFFE` |
| `surfaceVariant` | `#DEE4E0` | `#313633` |
| `onSurfaceVariant` | `#141E17` | `#E7F4EA` |
| `inverseSurface` | `#2D312E` | `#DEE4E0` |
| `inverseOnSurface` | `#ECF2EE` | `#2D312E` |
| `inversePrimary` | `#96D5A9` | `#2E6A45` |
| `surfaceContainerLowest` | `#FFFFFF` | `#0B0F0C` |
| `surfaceContainerLow` | `#EFF5F1` | `#181C1A` |
| `surfaceContainer` | `#EAEFEB` | `#1C211E` |
| `surfaceContainerHigh` | `#E4EAE5` | `#272B28` |
| `surfaceContainerHighest` | `#DEE4E0` | `#313633` |
| `surfaceDim` | `#D6DBD7` | `#101411` |
| `surfaceBright` | `#F5FBF6` | `#363A37` |
| `outline` | `#28332B` | `#D8E6DC` |
| `outlineVariant` | `#BFC9C2` | `#414943` |

## Contrast

WCAG 2 ratios, computed from the hex values.

| Pair | Light | Dark |
| --- | --- | --- |
| `onPrimary` on `primary` | 13.08:1 | 18.55:1 |
| `onPrimaryContainer` on `primaryContainer` | 9.34:1 | 12.39:1 |
| `onSecondary` on `secondary` | 13.11:1 | 18.54:1 |
| `onSecondaryContainer` on `secondaryContainer` | 9.28:1 | 12.29:1 |
| `onTertiary` on `tertiary` | 7.81:1 | 14.54:1 |
| `onTertiaryContainer` on `tertiaryContainer` | 9.34:1 | 12.37:1 |
| `onError` on `error` | 6.54:1 | 7.66:1 |
| `onErrorContainer` on `errorContainer` | 12.77:1 | 7.17:1 |
| `onSurface` on `surface` | 20.01:1 | 18.54:1 |
| `onSurfaceVariant` on `surfaceContainerHighest` | 13.26:1 | 10.86:1 |
| `inverseOnSurface` on `inverseSurface` | 11.63:1 | 10.24:1 |
| `inversePrimary` on `inverseSurface` | 7.79:1 | 4.99:1 |
| `outline` on `surface` | 12.52:1 | 14.40:1 |
| `outline` on `surfaceContainerLowest` | 13.14:1 | 14.96:1 |
| `outline` on `surfaceContainerLow` | 11.89:1 | 13.34:1 |
| `outline` on `surfaceContainer` | 11.29:1 | 12.66:1 |
| `outline` on `surfaceContainerHigh` | 10.76:1 | 11.13:1 |
| `outline` on `surfaceContainerHighest` | 10.18:1 | 9.54:1 |
| `error` on `surfaceContainerHighest` | 5.07:1 | 7.21:1 |
| `tertiary` on `surfaceContainerHighest` | 6.06:1 | 8.52:1 |
| `outlineVariant` on `surface` | 1.62:1 | 2.00:1 |

## Until ticket 223: `sadadPalette` and `sadadBrand`

Both are kept for now and read the roles above, so every screen recolours at once. Ticket 223 deletes `sadadPalette` and the money and hero fields of `sadadBrand`. New code reads `MaterialTheme.colorScheme`.

| Old field | Reads |
| --- | --- |
| `sadadBrand.owes`, `owesSoft`, `debt`, `debtSoft`, `badge`; palette `owes`, `owesSoft`, `debt`, `debtSoft`, `badge` | `error`, `errorContainer` |
| `sadadBrand.credit`, `creditSoft`; palette `credit` | `tertiary`, `tertiaryContainer` |
| palette `creditSoft` | `surfaceContainerHighest`. Screens draw `onSurface` text on it, which a dark light-mode `tertiaryContainer` would not hold. |
| `sadadBrand.link` | `primary` |
| `sadadBrand.heroStart`, `heroEnd`, `onHero`, `onHeroMuted`; palette `heroEnd`, `onHeroMuted` | `primaryContainer`, `onPrimaryContainer` (the hero is flat) |
| palette `primary` | light `primary`, dark `inversePrimary`: a dark green, because screens draw white on it |
| palette `accent` | light `secondary`, dark `primary` |
| palette `bg`, `surface`, `soft`, `card` | `surface`, `surfaceVariant`, `surfaceContainerHighest`, `surfaceContainerLowest` |
| palette `text`, `muted`, `line`, `warn` | `onSurface`, `onSurfaceVariant`, `outlineVariant`, `secondary` |
| `sadadBrand.syncPending`, `syncOffline` | unchanged brand literals (no Material slot) |

## Components

- `SadadButton` wraps `Button` (PRIMARY, DANGER), `FilledTonalButton` (SOFT), `OutlinedButton` (SURFACE) and `TextButton` (TEXT). It passes `ButtonDefaults.*Colors` from the roles above and one shape, `SadadButtonShape` (12 dp), until the screen tickets move to the stock pill. Press feedback is the M3 ripple; there is no press scale.
- `SadadPanel` is an `OutlinedCard` on `surfaceContainerLowest` with an `outlineVariant` border.
- `StickyActions` is a `Surface` on `surfaceContainerLowest`.
- `UndoSnackbar` is a stock `Snackbar`; its action inks in `SnackbarDefaults.actionColor` (`inversePrimary`).
