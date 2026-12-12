# 203: Saving in Quick Add shows an undo snackbar and goes straight to the next entry

Labels: blocked, priority:p1

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** The done step goes away. After «حفظ»:
- **From «+»** (no contact given): Quick Add opens a new blank entry straight away, with the contact step and search focused.
- **From a contact's «دين / دفعة»**: Quick Add returns to that Contact, with the snackbar shown there and the new balance visible.
A stock `Snackbar` on the shared host (202) names what was recorded, with «تراجع»: «سجّلت ٣٠ ₪ على أحمد · تراجع». A thin determinate stock progress ring counts down the 8-second window. When the window ends, the **Pending entry** is queued. Undo discards it, so nothing ever reaches the Outbox. The goal is speed: five customers in a queue, recorded one after another, faster than a pen.

**Blocked by:** {221}

**Risk:** medium (the commit path of every recorded debt and payment; nothing may be lost or recorded twice)

**Priority:** p1

## Evidence

Read at `2361e4f`:
- `QuickAddViewModel.kt`: `pending` commands, `commitJob`, `UNDO_WINDOW_MS = 8_000L`, `undo()`, `leave()`. The window lives in the screen's ViewModel, so it ends when the screen goes.
- `QuickAddScreen.kt` `QuickAddStep.DONE -> DoneStep(...)`, with tags `QuickAddTags.DONE` and `ANOTHER`.
- `ui/SadadApp.kt`: the QuickAdd destination opens ContactDetail with `popUpTo<QuickAdd> { inclusive = true }`.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Kept from the 2026-11-20 version (still the owner's decisions):
  - The pending entry moves out of the screen's ViewModel into an app-scoped holder on the graph (e.g. `PendingEntries`). It owns the timer and the commit, so it survives the screen changing.
  - A second save inside the first one's window commits the first at once, then shows the second's snackbar. One snackbar at a time.
  - `ON_STOP` or a trim request commits every pending entry, so a closed app never loses a record.
  - With TalkBack, the window is longer (`AccessibilityManager.calculateRecommendedTimeoutMillis`) and the text is announced.
  - Undo of a new person's first debt behaves as today (read `undo()` first).
  - The unusual-amount dialog still comes before save.
- New (Q33, Q34): the return-to-contact rule above. The snackbar sits above the bottom bar and the keyboard. The sentence uses the existing save sentence.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/quickadd/**`
- `app/src/main/kotlin/com/sadad/app/ui/components/UndoSnackbar.kt`
- `app/src/main/kotlin/com/sadad/app/ui/SadadApp.kt`
- `app/src/main/kotlin/com/sadad/app/ui/AppSnackbar.kt`
- `app/src/main/kotlin/com/sadad/app/AppGraph.kt`
- `app/src/main/res/values/strings_quickadd.xml`
- `app/src/test/kotlin/com/sadad/app/feature/quickadd/**`
- `app/src/test/kotlin/com/sadad/app/a11y/QuickAddA11yTest.kt`
- `app/src/test/kotlin/com/sadad/app/ui/NavigationTest.kt`

## Test first

- Save gives a blank contact step, one entry in the holder, and an empty outbox.
- After the window, one append and an empty holder.
- Undo inside the window: no append, ever.
- Save A, then save B inside A's window: A appended once, B pending.
- `ON_STOP` with a pending entry: appended once.
- The snackbar text matches the save sentence.
- `NavigationTest`: save from «+» stays on Quick Add, blank; save from a contact returns to that contact.

## Steps

1. Tests red.
2. The holder; the ViewModel hands commands to it and resets.
3. The snackbar with the countdown ring on the shared host.
4. Navigation after save (both cases).
5. Remove the done step, its tags and strings.
6. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec (money path: check exactly-once commit).

## Done when

- [ ] No done screen
- [ ] Blank entry after save from «+»; back to the contact after save from a contact
- [ ] Undo is a true no-op; no entry lost on background or kill
- [ ] CI `ci-ok` green

## Out of scope

Undo after the window (a reversal command); editable note suggestions (207).

## Stop and ask the human if

the server or ledger needs any change (it should not: the commands are unchanged).

## Commit

`feat(quickadd): saving shows an undo snackbar and opens the next entry`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
