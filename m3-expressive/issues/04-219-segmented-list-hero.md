# 219: One shared segmented list and one hero box for every screen

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** Prefactor: two shared UI parts the screen tickets reuse. (1) **Segmented list**: rows are stock `ListItem`s on `surfaceContainerLow`, with 3dp gaps, 28dp outer corners and 8dp inner corners by position in the group. Each row has a leading 40dp `primaryContainer` circle (initials or icon), a `bodyLarge` headline, `bodyMedium` supporting text in `onSurfaceVariant`, and a trailing slot. (2) **Hero box**: flat `primaryContainer`, 28dp corners, a label, a `displayMedium` money figure, and an optional line under it. No gradient, no shadow. A small helper gives the role colour for each balance word. No screen uses them yet.

**Blocked by:** {218}

**Risk:** low (new parts, no caller yet)

**Priority:** p2

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q13: segmented lists on People, the Statement, Contact detail, Home follow-ups and Store. Q12, Q20: flat hero, no custom shadow.
- If material3 1.5.0 ships segmented list shapes (`ListItemDefaults` / segmented APIs), use them. Otherwise apply `RoundedCornerShape`s by position to stock `ListItem`. Never custom-draw a row.
- Balance word colours (Q11): «عليه» `error`, «له» `tertiary`, «مسدد» `onSurfaceVariant`.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/ui/components/SegmentedList.kt`
- `app/src/main/kotlin/com/sadad/app/ui/components/HeroBox.kt`
- `app/src/main/kotlin/com/sadad/app/ui/components/BalanceWord.kt`
- `app/src/test/kotlin/com/sadad/app/ui/components/**`
- `app/src/test/kotlin/com/sadad/app/ui/BalanceWordTest.kt`

## Test first

- A group of 1, 2 and 3 rows gets the right shape per position (single = all 28dp; first = top 28dp, bottom 8dp; middle = 8dp; last = mirrored).
- The balance-word colour maps net > 0, < 0 and 0 to the three roles.
- The hero box shows its label, figure and optional line (Robolectric, by tag).

## Steps

1. Tests red. 2. Build both parts and the colour helper. 3. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Parts and tests in place; no screen changed
- [ ] CI `ci-ok` green

## Out of scope

Using them on screens (204, 205, 210, 220, 222).

## Stop and ask the human if

the 1.5.0 segmented API forces a shape the spec does not allow.

## Commit

`feat(ui): shared segmented list and hero box`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
