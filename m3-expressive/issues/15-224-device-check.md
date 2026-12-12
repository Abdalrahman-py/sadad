# 224: Expressive redesign device check: screenshots, predictive back and a release build (human)

Labels: ready-for-human, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** The owner checks the finished redesign on the phone: screenshots of every tab plus contact detail and Quick Add, in light and dark; predictive back scrubbing in RTL; the snackbar and undo countdown; the theme toggle. A release build goes through the release workflow (Sentry only on v* builds).

**Blocked by:** {223}

**Risk:** low

**Priority:** p2

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Human ticket. Launch with `am start` (never `adb shell monkey`), and stamp builds dev-<sha>.
- The open checks from the spec: the Arabic month-name format, and predictive back with the RTL slide.

## Files

Files you may edit:
- `.scratch/m3-expressive/device-check/**`

## Test first

- Not applicable (human check). Record the findings in `.scratch/m3-expressive/device-check/notes.md`.

## Steps

1. Install the dev build. 2. Screenshots, light and dark. 3. Check back and transitions. 4. File follow-up tickets for anything wrong.

## Skills

- `android-cli` for install and screenshots.

## Done when

- [ ] Screenshots saved
- [ ] Follow-ups filed or none needed
- [ ] CI `ci-ok` green

## Out of scope

Fixes (follow-up tickets).

## Stop and ask the human if

not applicable.

## Commit

`docs: expressive redesign device check notes`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
