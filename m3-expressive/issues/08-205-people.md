# 205: People has a stock search bar, segmented contact rows and a shrinking add FAB

Labels: blocked, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** People after this ticket:
- A stock `SearchBar` (56dp, `surfaceContainerHigh`, leading search, trailing `filter_alt` button opening the existing filter).
- An active filter shows as a stock `InputChip` with clear.
- Contacts in one scrolling segmented list (219). Each row has initials in the circle, the name, the last movement date, and the balance in its balance-word colour. Suppliers carry a stock badge.
- A stock extended tonal FAB «إضافة شخص» with `person_add`, which collapses to the icon on scroll.
- A clear no-results state.

**Blocked by:** {202}, {219}

**Risk:** low

**Priority:** p2

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/feature/people/PeopleScreen.kt`: `PeopleSearch`, `FilterButton`, `ActiveFilterChip`, `PeopleRowItem`, `SupplierBadge`, `AddPersonFab`, `NoResults`.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q4, Q22. The FAB icon is `person_add`, not edit.

## Files

Files you may edit:
- `app/src/main/kotlin/com/sadad/app/feature/people/**`
- `app/src/main/res/values/strings_people.xml`
- `app/src/test/kotlin/com/sadad/app/feature/people/**`
- `app/src/test/kotlin/com/sadad/app/a11y/PeopleA11yTest.kt`

## Test first

- `PeopleScreenTest`: search filters the rows; the filter chip shows and clears; a row shows name, date and amount; a supplier row shows the badge; no results; the FAB opens the add form.

## Steps

1. Tests red. 2. Search bar and chip. 3. Segmented rows. 4. FAB. 5. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Stock SearchBar, InputChip, extended FAB
- [ ] Segmented rows with money colours
- [ ] CI `ci-ok` green

## Out of scope

List-detail and rail (213).

## Stop and ask the human if

the stock SearchBar cannot keep the current filter behaviour.

## Commit

`feat(people): stock search bar, segmented rows and add FAB`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
