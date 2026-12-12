# 223: The old palette, brand money fields and hand-made shadows are gone, and CI blocks colour literals

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** The **contract** step after the expand in 218. It deletes `SadadPalette`, `sadadPalette` and `LocalSadadPalette`, the money and hero fields of `SadadBrand` (anything left there has no Material slot, such as the sync colours), and the `softShadow` helper. `StyleScanTest` gains rules that fail CI on any `Color(0x` outside the theme's colour schemes and on any shadow helper.

**Blocked by:** {204}, {210}, {205}, {220}, {221}, {203}, {222}, {208}

**Risk:** low (deletion after every caller moved)

**Priority:** p2

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q20, Q21. Brand values with no Material slot (sync dot) may stay in the theme module only.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/ui/theme/**`
- `app/src/main/kotlin/com/sadad/app/ui/components/**`
- `app/src/main/kotlin/com/sadad/app/ui/**`
- `app/src/test/kotlin/com/sadad/app/ui/**`
- `docs/ui-theme.md`

## Test first

- `StyleScanTest`: the colour-literal and shadow rules fail first (they find the leftovers), then pass after the deletions.

## Steps

1. Rules red. 2. Delete the old palette, the brand money fields and `softShadow`. 3. Fix any leftover reader. 4. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] No SadadPalette, no softShadow
- [ ] CI fails on a new Color(0x…) outside the theme
- [ ] CI `ci-ok` green

## Out of scope

New colours.

## Stop and ask the human if

a reader outside ui/ still needs a palette field.

## Commit

`refactor(theme): delete the old palette and block colour literals`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
