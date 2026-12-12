> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** Every screen not covered by 203–205, 210, 220–222 moves to stock Material 3 Expressive parts and reads only scheme roles: sign-in, password change, awaiting approval, contact form, contact picker, notifications, trash, recovery, app update, photo editor, lock. Dialogs go through the confirm dialog wrapper on the stock `AlertDialog` (28dp), and destructive confirms use `error` colours. Loading uses `LoadingIndicator`. Lists use the segmented list (219) where a screen shows a list. After this ticket no feature file reads `sadadPalette`.

**Blocked by:** #373

**Risk:** low

**Priority:** p3

## Evidence

Read at `2361e4f`:
- `sadadPalette` is read in 25 main files at `2361e4f`. `Color(0x…)` appears in NotificationsScreen, Blocks.kt, QuickAddScreen, HomeScreen and SadadTheme.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q15, Q21, Q30. This rewrite replaces the 2026-11-21 version: the roles now come from 218.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/contacts/ContactDetailScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/quickadd/QuickAddScreen.kt`
- `app/src/main/kotlin/com/sadad/app/ui/SadadApp.kt`
- `app/src/main/kotlin/com/sadad/app/feature/auth/**`
- `app/src/main/kotlin/com/sadad/app/feature/contactform/**`
- `app/src/main/kotlin/com/sadad/app/feature/contactpicker/**`
- `app/src/main/kotlin/com/sadad/app/feature/notifications/**`
- `app/src/main/kotlin/com/sadad/app/feature/trash/**`
- `app/src/main/kotlin/com/sadad/app/feature/recovery/**`
- `app/src/main/kotlin/com/sadad/app/feature/updates/**`
- `app/src/main/kotlin/com/sadad/app/feature/photo/**`
- `app/src/main/kotlin/com/sadad/app/feature/lock/**`
- `app/src/main/kotlin/com/sadad/app/ui/components/**`
- `app/src/main/res/values/**`
- `app/src/test/kotlin/com/sadad/app/feature/**`
- `app/src/test/kotlin/com/sadad/app/a11y/**`
- `app/src/test/kotlin/com/sadad/app/ui/components/**`

## Test first

- The existing screen and a11y tests for each screen stay green. Add a test only where behaviour changes, such as the destructive confirm colour role.

## Steps

1. Screen by screen: swap to stock parts and roles. 2. Remove `sadadPalette` reads from feature files. 3. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] No feature file reads sadadPalette
- [ ] Dialogs on stock AlertDialog; LoadingIndicator for loading
- [ ] CI `ci-ok` green

## Out of scope

Screens owned by the other tickets.

## Stop and ask the human if

a screen needs a layout decision the spec does not cover.

## Commit

`feat(app): remaining screens on stock Expressive parts`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)

