# 221: Quick Add uses stock Expressive toggle buttons, filter chips and tonal keypad keys

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** Quick Add keeps its steps and its logic; only the controls change. Debt or payment mode becomes a stock connected `ToggleButton` group (دين | دفعة). Quick chips become stock `FilterChip`s. Keypad keys are stock `FilledTonalButton`s (pill shape), and delete uses the `backspace` Symbol. Quick Add stays a full-screen route.

**Blocked by:** {202}

**Risk:** low (no logic change)

**Priority:** p2

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/feature/quickadd/QuickAddScreen.kt`: `ModeToggle`, `ModeCell`, `Keypad`, `Chip`, `SearchField`, `PersonRow`, and hard-coded colours.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q25. No custom press-scale; the stock button shape morph is the press feedback.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/quickadd/QuickAddScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/quickadd/QuickAddNewPersonStep.kt`
- `app/src/main/kotlin/com/sadad/app/feature/quickadd/FrequentItemsEditor.kt`
- `app/src/main/res/values/strings_quickadd.xml`
- `app/src/test/kotlin/com/sadad/app/feature/quickadd/QuickAddChipsTest.kt`
- `app/src/test/kotlin/com/sadad/app/feature/quickadd/FrequentItemsEditorTest.kt`
- `app/src/test/kotlin/com/sadad/app/a11y/QuickAddA11yTest.kt`

## Test first

- `QuickAddChipsTest`: chips toggle as before. A11y: the mode toggles read as selected or not; keypad keys have labels.

## Steps

1. Tests red where behaviour is visible. 2. Swap the controls. 3. Remove `Color(0x…)` from the Quick Add files. 4. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Stock ToggleButton group, FilterChips, tonal keys
- [ ] No colour literals in Quick Add
- [ ] CI `ci-ok` green

## Out of scope

The done step and snackbar (203).

## Stop and ask the human if

the connected ToggleButton group is still experimental in a way that blocks release builds.

## Commit

`feat(quickadd): stock Expressive toggles, chips and keypad`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
