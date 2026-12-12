# 204: The الحركات tab opens on today, groups movements by day, and keeps its export FAB

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** The Statement (الحركات tab) after this ticket:
- It **opens on today** (the Day preset) from the bottom bar. The route gains an optional period argument, so Home's month card can open it on this month.
- The chosen period survives tab switches, through the existing tab state restore. A cold start always opens on today.
- Movements are grouped under day headers (`titleSmall`), and each day is one segmented group (219) with the balance-word colour on amounts. A Movement opens its Contact.
- Search and filter stay as stock parts. The period presets (day, month, year, all) and the custom range stay.
- The **export FAB stays** on this screen, so the top bar stays clean (Q23), and it shrinks to its icon on scroll. It uses a stock extended FAB.

**Blocked by:** {202}, {219}

**Risk:** low

**Priority:** p2

## Evidence

Read at `2361e4f`:
- `HistoryViewModel`: `initialPeriod = Period.Month(YearMonth.now(clock))`; `PeriodPreset` has DAY, MONTH, YEAR, ALL.
- Route `Activity` (`ui/Routes.kt`) has no argument; `ActivityScreen` hosts the History screen.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q23, Q31, Q32: Day by default; Month only from the Home month card; period kept across tab switches; today on a cold start.
- Glossary: the tab shows the **Statement**, one **Movement** per row. It is not **Activity** (the change-event feed).

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/history/**`
- `app/src/main/kotlin/com/sadad/app/feature/activity/ActivityScreen.kt`
- `app/src/main/kotlin/com/sadad/app/ui/Routes.kt`
- `app/src/main/kotlin/com/sadad/app/ui/SadadApp.kt`
- `app/src/main/res/values/strings_history.xml`
- `app/src/test/kotlin/com/sadad/app/feature/history/**`
- `app/src/test/kotlin/com/sadad/app/a11y/ActivityA11yTest.kt`
- `app/src/test/kotlin/com/sadad/app/ui/NavigationTest.kt`

## Test first

- `HistoryViewModelTest`: no argument means Day today; the month argument means this month.
- `HistoryScreenTest`: day headers and grouped rows; the export FAB present.
- `NavigationTest`: pick Month, switch tab and come back, and Month is still selected.

## Steps

1. Tests red. 2. Route argument and default. 3. Day grouping with the segmented list. 4. Export FAB restyle. 5. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Opens on today; month argument works; period kept across tabs
- [ ] Day-grouped segmented rows; export FAB kept
- [ ] CI `ci-ok` green

## Out of scope

Analytics (209); export file format changes.

## Stop and ask the human if

the route argument breaks a deep link or a notification target.

## Commit

`feat(history): the statement opens on today and groups movements by day`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
