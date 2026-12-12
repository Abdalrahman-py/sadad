# 218: The app runs on the Material 3 Expressive theme with high-contrast green roles

Labels: blocked, priority:p1

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** The theme becomes `MaterialExpressiveTheme` with the owner's high-contrast green light and dark schemes, stock Expressive shapes, the stock M3 type scale with tabular digits, and `MotionScheme.expressive()`. Money colours become scheme roles. This is the **expand** step: `sadadPalette` and `sadadBrand` stay for now, but read the new roles, so every screen recolours at once and nothing breaks. Ticket 223 deletes them. `docs/ui-theme.md` is rewritten for the new roles.

**Blocked by:** {216}

**Risk:** medium (every screen changes colour; contrast must hold in both themes)

**Priority:** p1

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/ui/theme/SadadTheme.kt`: `SadadLightPalette`/`SadadDarkPalette`, `colorsFor`, `SadadShapes` (12dp), a custom six-size `SadadTypography` with `tnum`, and `MaterialTheme`.
- `app/src/test/kotlin/com/sadad/app/ui/theme/ThemeRolesTest.kt` pins the ticket-201 values and contrast rules.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- **Roles (Q2):** the canvas prompt's high-contrast values, listed in GRILL.md and the spec. Light: primary #00391C, primaryContainer #12512E, surface #F5FBF6, surfaceContainerLow…Highest #EFF5F1/#EAEFEB/#E4EAE5/#DEE4E0, onSurface #000000, error #B3261E, and the rest. Dark: primary #C6FED6, primaryContainer #96D5A9, surface #101411, and the rest. Copy all of them from the spec.
- **Changes to the prompt:** `outlineVariant` is lighter than `outline` (dividers only); `outline` is at least 3:1 on every surface role (Q2, Q15). Every `on*` pair is at least 4.5:1.
- **Money roles (Q11):** «عليه» = `error`/`errorContainer`; «له» = `tertiary`/`tertiaryContainer` (teal; light container #1E4D54, dark #9FCFD6); choose a `tertiary` that passes contrast. «مسدد» = `onSurfaceVariant`. Repoint `sadadBrand.owes*`, `credit*` and `debt*` to these roles for now.
- **Forced consequences:** light `primaryContainer` is dark green with white text, so the hero, tonal FAB and avatar circles turn dark in light mode. Credit moves from amber to teal. Light `onSurface` is pure black.
- **Shapes (Q6):** stock Expressive `Shapes` (drop the 12dp override). Pill buttons, 20dp cards and 28dp dialogs come from the components.
- **Type (Q14):** stock M3 `Typography()` in the system face, with `fontFeatureSettings = "tnum"` on every style.
- No dynamic colour. The theme follows the system or the owner's theme preference, as today.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/ui/theme/**`
- `app/src/test/kotlin/com/sadad/app/ui/theme/**`
- `app/src/test/kotlin/com/sadad/app/ui/ThemeTest.kt`
- `docs/ui-theme.md`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/values-night/themes.xml`

## Test first

- `ThemeRolesTest`: pin every new light and dark role; `outline` at least 3:1 on surface and every container; every `on*` pair at least 4.5:1; containers distinct and ordered; `error`, `tertiary` and `onSurfaceVariant` distinct from each other in both themes.
- `SadadThemeTest`: the theme supplies the expressive motion scheme and the stock shapes, and the type styles carry `tnum`.

## Steps

1. Tests red.
2. Write the schemes, money roles, shapes, type and motion. Wrap `MaterialExpressiveTheme`.
3. Point `sadadPalette` and `sadadBrand` fields at the matching roles, so old reads get the new colours.
4. Rewrite `docs/ui-theme.md`: the role table, the money roles, "no colour literal outside the theme" and "outline ≥ 3:1". Delete the 201 table.
5. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Both schemes match the spec values (except outlineVariant and tertiary, as decided)
- [ ] Contrast rules pass in tests
- [ ] docs/ui-theme.md rewritten
- [ ] CI `ci-ok` green

## Out of scope

Deleting sadadPalette or sadadBrand money fields (223); screen layout changes (screen tickets).

## Stop and ask the human if

a prompt value fails the 4.5:1 or 3:1 rule in a way that cannot be fixed by the outlineVariant and tertiary changes alone.

## Commit

`feat(theme): Material 3 Expressive theme with high-contrast green roles`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
