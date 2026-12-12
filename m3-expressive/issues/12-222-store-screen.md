# 222: The المتجر screen uses segmented settings and a theme toggle group

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** المتجر after this ticket: settings sections are segmented groups (219) of stock `ListItem`s with a stock `Switch` or a chevron. The theme choice (system, light, dark) is a connected stock `ToggleButton` group. There is no search bar. The sync and last-sync rows keep their meaning.

**Blocked by:** {202}, {219}

**Risk:** low

**Priority:** p2

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/feature/settings/StoreScreen.kt`, `SettingsSections.kt`, `SettingsModules.kt`, `ThemePreference.kt`.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q26: no search on المتجر.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/settings/**`
- `app/src/main/res/values/strings_settings.xml`
- `app/src/test/kotlin/com/sadad/app/feature/settings/**`
- `app/src/test/kotlin/com/sadad/app/a11y/StoreA11yTest.kt`

## Test first

- `SettingsScreenTest`: the sections render; the theme toggle sets the preference; no search field. `ThemePreferenceTest` unchanged.

## Steps

1. Tests red. 2. Segmented sections. 3. Theme toggle group. 4. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Segmented settings; theme ToggleButton group; no search
- [ ] CI `ci-ok` green

## Out of scope

New settings.

## Stop and ask the human if

a setting has no stock control that fits.

## Commit

`feat(settings): segmented store settings and theme toggle`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
