# 220: Contact detail shows a hero balance, a دين/دفعة button group and a segmented timeline

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** Contact detail after this ticket:
- The balance sits in the shared hero box (219), with its balance word «عليه / له / مسدد» in the role colour.
- «دين» (filled) and «دفعة» (tonal) sit in one stock Expressive `ButtonGroup`.
- Call, WhatsApp and share are stock `FilledTonalIconButton`s.
- The overflow is a stock `DropdownMenu`.
- The timeline has month headers, and each month is a segmented group.
- Deleting a Movement asks first, in the stock dialog with an `error` confirm button, then shows an Undo snackbar on the shared host.

**Blocked by:** {202}, {219}

**Risk:** low (delete keeps its current command path)

**Priority:** p2

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/feature/contacts/ContactDetailScreen.kt`: `ContactTopBar`, `MenuRow`, `RoundButton`, `BalanceBlock`, `MonthHeader`, `MovementRow`, `RecordActions`, `UndoDeleteSnackbar`.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q24, Q30. The undo snackbar moves to the shared host from 202; the delete logic is unchanged.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/contacts/**`
- `app/src/main/kotlin/com/sadad/app/ui/components/ConfirmDialog.kt`
- `app/src/main/res/values/strings_contacts.xml`
- `app/src/test/kotlin/com/sadad/app/feature/contacts/**`
- `app/src/test/kotlin/com/sadad/app/a11y/ContactA11yTest.kt`

## Test first

- `ContactDetailScreenTest`: the hero shows net and balance word; the button group opens Quick Add as debt or payment; the icon buttons fire their actions; delete shows confirm, and confirm then shows Undo.

## Steps

1. Tests red. 2. Hero, button group, icon buttons, menu. 3. Segmented timeline. 4. Delete flow on the shared host. 5. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Stock ButtonGroup, tonal icon buttons, DropdownMenu
- [ ] Segmented timeline; confirm then Undo on delete
- [ ] CI `ci-ok` green

## Out of scope

Quick Add itself (221, 203).

## Stop and ask the human if

ButtonGroup cannot carry the current RTL order.

## Commit

`feat(contacts): hero balance, button group and segmented timeline`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
